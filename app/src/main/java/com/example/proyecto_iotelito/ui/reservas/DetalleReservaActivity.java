package com.example.proyecto_iotelito.ui.reservas;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.NotificacionRepository;
import com.example.proyecto_iotelito.data.ReservaRepository;
import com.example.proyecto_iotelito.data.SampleData;
import com.example.proyecto_iotelito.data.TaxiRepository;
import com.example.proyecto_iotelito.ui.taxi.TaxistaAsignadoActivity;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.model.Reserva;
import com.example.proyecto_iotelito.ui.booking.DetalleHotelActivity;
import com.example.proyecto_iotelito.ui.pago.CheckoutActivity;

import java.util.Locale;

/**
 * Detalle de una reserva: estado, resumen y acciones (chatear, ver hotel
 * y, solo el último día de una estadía en curso, realizar el checkout).
 */
public class DetalleReservaActivity extends AppCompatActivity {

    public static final String EXTRA_RESERVA_ID = "extra_reserva_id";
    public static final String EXTRA_NOTIFICACION_ID = "extra_notificacion_id";
    private Hotel hotelMostrado;
    private Reserva reservaMostrada;
    private int solicitudTaxi=-1;
    private boolean taxiFinalizado=false;
    private java.util.List<com.example.proyecto_iotelito.data.hoteladmin.HotelOperationsCodec.ServiceLine> serviciosSolicitados =
            java.util.Collections.emptyList();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detalle_reserva);
        int reservaId=getIntent().getIntExtra(EXTRA_RESERVA_ID,-1);
        findViewById(R.id.btn_estado_taxi_reserva).setVisibility(View.VISIBLE);
        findViewById(R.id.btn_estado_taxi_reserva).setOnClickListener(v->{
            Intent intent=solicitudTaxi>=0?new Intent(this,TaxistaAsignadoActivity.class).putExtra(TaxiRepository.EXTRA_ID,solicitudTaxi)
                :reservaMostrada!=null&&com.example.proyecto_iotelito.data.TaxiBenefitPolicy.puedeSolicitar(reservaMostrada,hotelMostrado)
                ?new Intent(this,com.example.proyecto_iotelito.ui.taxi.BeneficioTaxiActivity.class).putExtra(com.example.proyecto_iotelito.ui.taxi.BeneficioTaxiActivity.EXTRA_RESERVA_ID,reservaId)
                :new Intent(this,com.example.proyecto_iotelito.ui.taxi.MisTaxisActivity.class);
            startActivity(intent);
        });
        if (reservaId > 0) com.example.proyecto_iotelito.data.taxiapi.TaxiTasks.poll(this, 5000,
                () -> TaxiRepository.buscar(this, reservaId),
                pedido -> {
                    if (pedido == null) {
                        solicitudTaxi = -1;
                        taxiFinalizado = false;
                    } else {
                        solicitudTaxi = pedido.optInt("id", reservaId);
                        String est = pedido.optString("estado");
                        taxiFinalizado = "FINALIZADO".equals(est) || "CANCELADO".equals(est);
                    }
                    actualizarTaxi();
                },
                error -> { solicitudTaxi = -1; taxiFinalizado = false; actualizarTaxi(); });
        ReservaRepository.getInstance(this).observarTodas().observe(this,rows->{
            if(hotelMostrado==null)return;
            for(Reserva row:rows)if(row.id==reservaId){pintarReserva(row,hotelMostrado);break;}
        });

        int notificacionId = getIntent().getIntExtra(EXTRA_NOTIFICACION_ID, -1);
        if (notificacionId != -1) {
            NotificacionRepository.getInstance(this).marcarLeida(notificacionId);
        }
    }

    private void pintarReserva(Reserva reserva, Hotel hotel) {
        hotelMostrado=hotel;reservaMostrada=reserva;actualizarTaxi();
        if (getIntent().getBooleanExtra(com.example.proyecto_iotelito.notification.ClientCheckoutAlerts.EXTRA_CHECKOUT_ALERT, false)) {
            com.example.proyecto_iotelito.notification.ClientCheckoutAlerts.markRead(this, reserva.id);
        }
        View subHeader = findViewById(R.id.sub_header);
        subHeader.findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        ((TextView) subHeader.findViewById(R.id.tv_title)).setText(hotel.name);

        boolean enCurso = reserva.esActiva() && reserva.estado != Reserva.Estado.EN_CHECKOUT && reserva.estaEnCurso();
        TextView tvEstadoPill = findViewById(R.id.tv_estado_pill);
        int colorFondo = enCurso ? R.color.io_teal : EstadoUi.colorFondo(reserva.estado);
        int colorTexto = enCurso ? R.color.white : EstadoUi.colorTexto(reserva.estado);
        tvEstadoPill.setText(enCurso ? getString(R.string.estado_en_curso) : EstadoUi.texto(this, reserva.estado));
        tvEstadoPill.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this, colorFondo)));
        tvEstadoPill.setTextColor(ContextCompat.getColor(this, colorTexto));
        ((TextView) findViewById(R.id.tv_mensaje_estado)).setText(mensajeEstado(reserva));

        ((TextView) findViewById(R.id.tv_hotel_nombre)).setText(hotel.name);
        bindRow(R.id.row_habitacion, R.string.label_habitacion,
                getString(R.string.habitacion_con_numero, reserva.roomName, reserva.roomNumber));
        bindRow(R.id.row_fechas, R.string.label_fechas, reserva.rangoFechasTexto());
        bindRow(R.id.row_noches, R.string.label_noches,
                getResources().getQuantityString(R.plurals.noches_plural, reserva.noches, reserva.noches));
        bindRow(R.id.row_huespedes, R.string.label_huespedes_dp, reserva.huespedes);
        bindRow(R.id.row_codigo, R.string.label_codigo, reserva.codigo);
        pintarImportes(reserva);

        View btnCheckout = findViewById(R.id.btn_realizar_checkout);
        View btnVerHotel = findViewById(R.id.btn_ver_hotel);

        btnCheckout.setVisibility(puedeSolicitarSalida(reserva) ? View.VISIBLE : View.GONE);
        btnCheckout.setOnClickListener(v -> {
            Intent intent = new Intent(this, CheckoutActivity.class);
            intent.putExtra(CheckoutActivity.EXTRA_RESERVA_ID, reserva.id);
            startActivity(intent);
        });

        View comprobante = findViewById(R.id.btn_ver_comprobante);
        comprobante.setVisibility(reserva.estado == Reserva.Estado.EN_CHECKOUT
                || com.example.proyecto_iotelito.data.CheckoutPolicy.finalizada(reserva.estado.name()) ? View.VISIBLE : View.GONE);
        ((TextView)comprobante).setText(reserva.estado == Reserva.Estado.EN_CHECKOUT ? "Ver estado del checkout" : "Ver comprobante");
        comprobante.setOnClickListener(v -> startActivity(new Intent(this, com.example.proyecto_iotelito.ui.pago.CobroConfirmadoActivity.class)
                .putExtra(com.example.proyecto_iotelito.ui.pago.CobroConfirmadoActivity.EXTRA_RESERVA_ID, reserva.id)));
        View btnServicios = findViewById(R.id.btn_solicitar_servicios);
        boolean puedePedirServicios = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null
                && (reserva.estado == Reserva.Estado.CONFIRMADA || reserva.estado == Reserva.Estado.ACTIVA);
        btnServicios.setVisibility(puedePedirServicios ? View.VISIBLE : View.GONE);
        btnServicios.setOnClickListener(v -> abrirSelectorServicios(reserva, hotel));

        findViewById(R.id.btn_chatear).setVisibility(reserva.esActiva() ? View.VISIBLE : View.GONE);
        findViewById(R.id.btn_chatear).setOnClickListener(v -> {
            Intent intent = new Intent(this, ChatHotelActivity.class);
            intent.putExtra(ChatHotelActivity.EXTRA_HOTEL_ID, hotel.id);
            intent.putExtra(ChatHotelActivity.EXTRA_RESERVA_ID, reserva.id);
            startActivity(intent);
        });

        btnVerHotel.setVisibility(reserva.estado == Reserva.Estado.CANCELADA ? View.GONE : View.VISIBLE);
        btnVerHotel.setOnClickListener(v -> {
            Intent intent = new Intent(this, DetalleHotelActivity.class);
            intent.putExtra(DetalleHotelActivity.EXTRA_HOTEL_ID, hotel.id);
            startActivity(intent);
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        View checkout = findViewById(R.id.btn_realizar_checkout);
        checkout.setVisibility(View.GONE);
        int id = getIntent().getIntExtra(EXTRA_RESERVA_ID, -1);
        com.example.proyecto_iotelito.data.ClientDataLoader.reserva(this, id, (reserva, hotel) -> {
            pintarReserva(reserva, hotel);
            cargarServiciosSolicitados(reserva);
        });
    }

    private void cargarServiciosSolicitados(Reserva reserva) {
        if (reserva == null || com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() == null) return;
        com.example.proyecto_iotelito.data.ClientLocalTasks.run(this, this,
                () -> com.example.proyecto_iotelito.data.ReservaServiciosRepository.listar(reserva.id),
                lines -> {
                    serviciosSolicitados = lines;
                    if (reservaMostrada != null && reservaMostrada.id == reserva.id) {
                        pintarImportes(reservaMostrada);
                    }
                });
    }

    private void abrirSelectorServicios(Reserva reserva, Hotel hotel) {
        if (!com.example.proyecto_iotelito.data.ConexionCliente.disponible(this)) {
            android.widget.Toast.makeText(this, R.string.cliente_sin_conexion, android.widget.Toast.LENGTH_LONG).show();
            return;
        }
        View btn = findViewById(R.id.btn_solicitar_servicios);
        btn.setEnabled(false);
        com.example.proyecto_iotelito.data.ClientLocalTasks.run(this, this,
                () -> com.example.proyecto_iotelito.data.HotelCatalogRepository.serviciosDisponibles(hotel.id),
                servicios -> {
                    btn.setEnabled(true);
                    if (servicios.isEmpty()) {
                        android.widget.Toast.makeText(this, "Este hotel no tiene servicios adicionales disponibles.", android.widget.Toast.LENGTH_LONG).show();
                        return;
                    }
                    String[] etiquetas = new String[servicios.size()];
                    for (int i = 0; i < servicios.size(); i++) {
                        com.example.proyecto_iotelito.model.hoteladmin.Servicio s = servicios.get(i);
                        String precio = s.precio <= 0 ? "Gratuito" : String.format(Locale.US, "S/ %,.2f", s.precio)
                                + (s.unidad == null || s.unidad.trim().isEmpty() ? "" : " / " + s.unidad.trim());
                        etiquetas[i] = s.nombre + " (" + precio + ")";
                    }
                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                            .setTitle("Elige un servicio adicional")
                            .setItems(etiquetas, (dialog, which) -> elegirCantidadServicio(reserva, servicios.get(which)))
                            .setNegativeButton(R.string.btn_cancelar, null)
                            .show();
                }, () -> btn.setEnabled(true));
    }

    private void elegirCantidadServicio(Reserva reserva, com.example.proyecto_iotelito.model.hoteladmin.Servicio servicio) {
        final int[] cantidad = {1};
        android.widget.LinearLayout contenedor = new android.widget.LinearLayout(this);
        contenedor.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        contenedor.setPadding(pad, pad / 2, pad, 0);

        if (servicio.descripcion != null && !servicio.descripcion.trim().isEmpty()) {
            TextView tvDesc = new TextView(this);
            tvDesc.setText(servicio.descripcion.trim());
            tvDesc.setTextColor(ContextCompat.getColor(this, R.color.io_text_secondary));
            tvDesc.setTextSize(13f);
            contenedor.addView(tvDesc);
        }

        TextView tvSubtotal = new TextView(this);
        tvSubtotal.setPadding(0, pad / 2, 0, pad / 2);
        tvSubtotal.setTextColor(ContextCompat.getColor(this, R.color.io_teal));
        tvSubtotal.setTextSize(15f);
        tvSubtotal.setTypeface(null, android.graphics.Typeface.BOLD);

        android.widget.LinearLayout fila = new android.widget.LinearLayout(this);
        fila.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        fila.setGravity(android.view.Gravity.CENTER_VERTICAL);

        com.google.android.material.button.MaterialButton btnMenos = new com.google.android.material.button.MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnMenos.setText("−");
        TextView tvCant = new TextView(this);
        tvCant.setGravity(android.view.Gravity.CENTER);
        tvCant.setTextSize(16f);
        tvCant.setTextColor(ContextCompat.getColor(this, R.color.io_text_primary));
        tvCant.setPadding(pad, 0, pad, 0);
        com.google.android.material.button.MaterialButton btnMas = new com.google.android.material.button.MaterialButton(
                this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle);
        btnMas.setText("+");

        Runnable refrescar = () -> {
            tvCant.setText(String.valueOf(cantidad[0]));
            btnMenos.setEnabled(cantidad[0] > 1);
            btnMas.setEnabled(cantidad[0] < 10);
            double sub = servicio.precio * cantidad[0];
            tvSubtotal.setText(sub <= 0 ? "Subtotal: Gratuito"
                    : "Subtotal: " + formatMoney(sub));
        };
        refrescar.run();
        btnMenos.setOnClickListener(v -> { if (cantidad[0] > 1) { cantidad[0]--; refrescar.run(); } });
        btnMas.setOnClickListener(v -> { if (cantidad[0] < 10) { cantidad[0]++; refrescar.run(); } });

        fila.addView(btnMenos);
        fila.addView(tvCant);
        fila.addView(btnMas);
        contenedor.addView(tvSubtotal);
        contenedor.addView(fila);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(servicio.nombre)
                .setView(contenedor)
                .setNegativeButton(R.string.btn_cancelar, null)
                .setPositiveButton("Añadir servicio", (d, w) -> confirmarServicioAdicional(reserva, servicio, cantidad[0]))
                .show();
    }

    private void confirmarServicioAdicional(Reserva reserva, com.example.proyecto_iotelito.model.hoteladmin.Servicio servicio, int cantidad) {
        double subtotal = servicio.precio * cantidad;
        String montoTexto = subtotal <= 0 ? "Gratuito" : formatMoney(subtotal);
        String mensaje = "¿Confirmas solicitar " + servicio.nombre + " × " + cantidad + " (" + montoTexto + ")?\n\n"
                + "Este consumo quedará registrado en tu estadía y se incluirá automáticamente en el monto final del checkout.";
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("Confirmar servicio adicional")
                .setMessage(mensaje)
                .setNegativeButton(R.string.btn_cancelar, null)
                .setPositiveButton("Sí, confirmar", (d, w) -> guardarServicioAdicional(reserva, servicio, cantidad))
                .show();
    }

    private void guardarServicioAdicional(Reserva reserva, com.example.proyecto_iotelito.model.hoteladmin.Servicio servicio, int cantidad) {
        View btn = findViewById(R.id.btn_solicitar_servicios);
        btn.setEnabled(false);
        com.example.proyecto_iotelito.data.ClientLocalTasks.run(this, this, () -> {
            com.example.proyecto_iotelito.data.ReservaServiciosRepository.agregar(reserva.id, servicio, cantidad);
            return com.example.proyecto_iotelito.data.ReservaServiciosRepository.listar(reserva.id);
        }, lines -> {
            btn.setEnabled(true);
            serviciosSolicitados = lines;
            if (reservaMostrada != null) pintarImportes(reservaMostrada);
            android.widget.Toast.makeText(this, "Servicio registrado: " + servicio.nombre + " × " + cantidad,
                    android.widget.Toast.LENGTH_LONG).show();
        }, () -> btn.setEnabled(true));
    }

    private void actualizarTaxi(){
        TextView btn = findViewById(R.id.btn_estado_taxi_reserva);
        if (solicitudTaxi >= 0 && taxiFinalizado) {
            btn.setVisibility(View.GONE);
            return;
        }
        btn.setVisibility(View.VISIBLE);
        btn.setText(solicitudTaxi>=0?"Seguir mi taxi":reservaMostrada!=null&&com.example.proyecto_iotelito.data.TaxiBenefitPolicy.puedeSolicitar(reservaMostrada,hotelMostrado)?"Solicitar taxi de cortesía":"Mis solicitudes de taxi");
    }

    private void pintarImportes(Reserva reserva){
        com.example.proyecto_iotelito.data.ComprobanteCheckout receipt=reserva.comprobante;
        boolean finalized=com.example.proyecto_iotelito.data.CheckoutPolicy.finalizada(reserva.estado.name());
        bindRow(R.id.row_alojamiento_detalle,R.string.label_alojamiento_reserva,formatMoney(reserva.precioTotal));
        View extras=findViewById(R.id.row_adicionales_detalle);
        TextView note=findViewById(R.id.tv_motivo_adicional_detalle);
        double solicitadosTotal = com.example.proyecto_iotelito.data.hoteladmin.HotelOperationsCodec.servicesTotal(serviciosSolicitados);
        boolean tieneSolicitados = !serviciosSolicitados.isEmpty();
        extras.setVisibility(receipt!=null||finalized||reserva.estado==Reserva.Estado.EN_CHECKOUT||tieneSolicitados?View.VISIBLE:View.GONE);
        if (receipt != null) {
            bindRow(R.id.row_adicionales_detalle, R.string.label_adicionales_reserva, formatMoney(receipt.adicionales()));
            ((TextView)findViewById(R.id.tv_label_monto_total)).setText("Total cobrado (simulado)");
            ((TextView)findViewById(R.id.tv_monto_total)).setText(formatMoney(reserva.importeMostrado()));
            note.setVisibility(View.VISIBLE);
            note.setText(receipt.detalleAdicionales());
        } else if (finalized) {
            bindRow(R.id.row_adicionales_detalle, R.string.label_adicionales_reserva, "Por confirmar");
            ((TextView)findViewById(R.id.tv_label_monto_total)).setText("Total del cobro");
            ((TextView)findViewById(R.id.tv_monto_total)).setText("Por consultar");
            note.setVisibility(View.VISIBLE);
            note.setText("No se pudo confirmar el comprobante. Vuelve a consultar con conexión.");
        } else if (tieneSolicitados) {
            bindRow(R.id.row_adicionales_detalle, R.string.label_adicionales_reserva, formatMoney(solicitadosTotal));
            ((TextView)findViewById(R.id.tv_label_monto_total)).setText("Total estimado (con servicios)");
            ((TextView)findViewById(R.id.tv_monto_total)).setText(formatMoney(reserva.precioTotal + solicitadosTotal));
            note.setVisibility(View.VISIBLE);
            note.setText("Servicios solicitados en tu estadía:\n"
                    + com.example.proyecto_iotelito.data.ReservaServiciosRepository.resumenTexto(serviciosSolicitados));
        } else {
            bindRow(R.id.row_adicionales_detalle, R.string.label_adicionales_reserva, "Por confirmar");
            ((TextView)findViewById(R.id.tv_label_monto_total)).setText("Total de alojamiento");
            ((TextView)findViewById(R.id.tv_monto_total)).setText(formatMoney(reserva.importeMostrado()));
            note.setVisibility(View.GONE);
        }
    }

    private String mensajeEstado(Reserva reserva) {
        if (reserva.estado == Reserva.Estado.EN_CHECKOUT) return getString(R.string.checkout_pendiente_cliente);
        if (reserva.esActiva() && reserva.puedeHacerCheckout()) {
            return getString(R.string.mensaje_puede_checkout);
        }
        if (reserva.esActiva() && reserva.estado != Reserva.Estado.EN_CHECKOUT && reserva.estaEnCurso()) {
            return getString(R.string.mensaje_estado_en_curso);
        }
        return getString(EstadoUi.mensaje(reserva.estado));
    }

    private boolean puedeSolicitarSalida(Reserva reserva) {
        return com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null
                ? reserva.puedeSolicitarCheckout() : reserva.puedeHacerCheckout();
    }

    private void bindRow(int rowId, int labelRes, String value) {
        View row = findViewById(rowId);
        ((TextView) row.findViewById(R.id.tv_label)).setText(labelRes);
        ((TextView) row.findViewById(R.id.tv_value)).setText(value);
    }

    private String formatMoney(double amount) {
        return "S/ " + String.format(Locale.US, "%,.2f", amount);
    }
}
