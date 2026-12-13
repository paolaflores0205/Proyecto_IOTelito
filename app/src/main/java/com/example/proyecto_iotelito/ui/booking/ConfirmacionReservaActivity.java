package com.example.proyecto_iotelito.ui.booking;

import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.ScrollView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.proyecto_iotelito.MainActivity;
import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.ReservaRepository;
import com.example.proyecto_iotelito.data.SampleData;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.model.OpcionHabitaciones;
import com.example.proyecto_iotelito.model.Reserva;

import java.util.Locale;
import java.util.Random;

/**
 * Resumen de la reserva + formulario de pago (simulado). Valida que
 * los campos no estén vacíos usando {@link EditText#setError}
 * (Clase 3.2 - Elementos de UI) antes de confirmar.
 */
public class ConfirmacionReservaActivity extends AppCompatActivity {

    public static final String EXTRA_HOTEL_ID = "extra_hotel_id";
    public static final String EXTRA_TOTAL = "extra_total";

    private Hotel hotel;
    private BookingSelection bookingSelection;
    private OpcionHabitaciones opcionHabitaciones;
    private double total;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_confirmacion_reserva);

        int hotelId = getIntent().getIntExtra(EXTRA_HOTEL_ID, 1);
        com.example.proyecto_iotelito.data.ClientDataLoader.hotel(this, hotelId, loadedHotel -> {
        hotel = loadedHotel;
        if (!hotel.active || !hotel.hasInventory) { finish(); return; }
        bookingSelection = BookingSelection.from(getIntent());
        opcionHabitaciones = (OpcionHabitaciones) getIntent().getSerializableExtra(
                OpcionesHabitacionesActivity.EXTRA_OPCION);
        if (opcionHabitaciones == null) {
            java.util.List<OpcionHabitaciones> opciones =
                    com.example.proyecto_iotelito.data.GeneradorOpcionesHabitaciones.generar(
                            com.example.proyecto_iotelito.data.InventarioCliente.habitaciones(hotel),
                            bookingSelection.adultos, bookingSelection.ninos);
            if (opciones.isEmpty()) {
                finish();
                return;
            }
            opcionHabitaciones = opciones.get(0);
        }
        total = getIntent().getDoubleExtra(
                EXTRA_TOTAL, opcionHabitaciones.precioPorNoche() * bookingSelection.noches());

        View subHeader = findViewById(R.id.sub_header);
        subHeader.findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        ((TextView) subHeader.findViewById(R.id.tv_title)).setText(R.string.titulo_confirmacion);

        ((TextView) findViewById(R.id.tv_hotel_nombre)).setText(hotel.name);

        bindRow(R.id.row_habitacion, R.string.label_habitacion,
                opcionHabitaciones.resumenTipos(), false);
        bindRow(R.id.row_fechas, R.string.label_fechas, bookingSelection.textoFechas(), false);
        bindRow(R.id.row_huespedes, R.string.label_huespedes_dp,
                bookingSelection.textoHuespedes(this), false);
        bindRow(R.id.row_precio_noche, R.string.label_precio_noche,
                formatMoney(opcionHabitaciones.precioPorNoche()), true);

        ((TextView) findViewById(R.id.tv_monto_total)).setText(formatMoney(total));

        EditText etNumero = findViewById(R.id.et_numero_tarjeta);
        EditText etVencimiento = findViewById(R.id.et_vencimiento);
        EditText etCvv = findViewById(R.id.et_cvv);
        configurarFormatoTarjeta(etNumero);
        configurarFormatoVencimiento(etVencimiento);
        configurarTeclado(findViewById(R.id.scroll_confirmacion), etNumero, etVencimiento, etCvv);

        findViewById(R.id.btn_confirmar_reserva).setOnClickListener(v -> onConfirmar());
        findViewById(R.id.btn_volver_inicio_error).setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra(MainActivity.EXTRA_OPEN_TAB, R.id.nav_explorar);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
        });
    }

    /** Mantiene el campo activo visible incluso en dispositivos con teclado flotante o edge-to-edge. */
    private void configurarTeclado(ScrollView scrollView, EditText... campos) {
        // IoTelitoApplication reserva el espacio del IME en el contenedor de la pantalla.
        // Desplazar después del layout evita medir contra la altura anterior del teclado.
        Runnable mostrarCampo = () -> {
            View focused = getCurrentFocus();
            if (!(focused instanceof EditText)) return;
            Rect rect = new Rect(0, -dp(24), focused.getWidth(), focused.getHeight() + dp(24));
            focused.requestRectangleOnScreen(rect, false);
        };
        ViewCompat.setOnApplyWindowInsetsListener(scrollView, (view, windowInsets) -> {
            if (windowInsets.isVisible(WindowInsetsCompat.Type.ime())) scrollView.post(mostrarCampo);
            return windowInsets;
        });
        scrollView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t != ob - ot) scrollView.post(mostrarCampo);
        });
        for (int i = 0; i < campos.length; i++) {
            EditText campo = campos[i];
            final int siguiente = i + 1;
            campo.setOnFocusChangeListener((view, tieneFoco) -> {
                if (tieneFoco) scrollView.post(mostrarCampo);
            });
            campo.setOnEditorActionListener((view, action, event) -> {
                if (action == android.view.inputmethod.EditorInfo.IME_ACTION_NEXT && siguiente < campos.length) {
                    campos[siguiente].requestFocus();
                    return true;
                }
                if (action == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                    androidx.core.view.WindowCompat.getInsetsController(getWindow(), scrollView)
                            .hide(WindowInsetsCompat.Type.ime());
                    campo.clearFocus();
                    return true;
                }
                return false;
            });
        }
        ViewCompat.requestApplyInsets(scrollView);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Agrupa el número de tarjeta de 4 en 4 dígitos mientras el usuario escribe (ej. 1234 5678 9012 3456). */
    private void configurarFormatoTarjeta(EditText et) {
        // inputType="number" adjunta un DigitsKeyListener que solo deja pasar dígitos;
        // hay que ampliarlo para que también acepte el espacio que insertamos nosotros.
        et.setKeyListener(DigitsKeyListener.getInstance("0123456789 "));
        et.addTextChangedListener(new TextWatcher() {
            private boolean actualizando = false;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable editable) {
                if (actualizando) {
                    return;
                }
                actualizando = true;

                String soloDigitos = editable.toString().replaceAll("[^0-9]", "");
                if (soloDigitos.length() > 16) {
                    soloDigitos = soloDigitos.substring(0, 16);
                }

                StringBuilder formateado = new StringBuilder();
                for (int i = 0; i < soloDigitos.length(); i++) {
                    if (i > 0 && i % 4 == 0) {
                        formateado.append(' ');
                    }
                    formateado.append(soloDigitos.charAt(i));
                }

                editable.replace(0, editable.length(), formateado.toString());
                actualizando = false;
            }
        });
    }

    /** Inserta el "/" apenas se completan los 2 dígitos del mes (ej. 12/25). */
    private void configurarFormatoVencimiento(EditText et) {
        // mismo motivo que en configurarFormatoTarjeta: hay que permitir el "/" en el filtro.
        et.setKeyListener(DigitsKeyListener.getInstance("0123456789/"));
        et.addTextChangedListener(new TextWatcher() {
            private boolean actualizando = false;

            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable editable) {
                if (actualizando) {
                    return;
                }
                actualizando = true;

                String soloDigitos = editable.toString().replaceAll("[^0-9]", "");
                if (soloDigitos.length() > 4) {
                    soloDigitos = soloDigitos.substring(0, 4);
                }

                String formateado = soloDigitos.length() >= 2
                        ? soloDigitos.substring(0, 2) + "/" + soloDigitos.substring(2)
                        : soloDigitos;

                editable.replace(0, editable.length(), formateado);
                actualizando = false;
            }
        });
    }

    private void bindRow(int rowId, int labelRes, String value, boolean tealValue) {
        View row = findViewById(rowId);
        ((TextView) row.findViewById(R.id.tv_label)).setText(labelRes);
        TextView tvValue = row.findViewById(R.id.tv_value);
        tvValue.setText(value);
        if (tealValue) {
            tvValue.setTextColor(ContextCompat.getColor(this, R.color.io_teal));
        }
    }

    private void onConfirmar() {
        EditText etNumero = findViewById(R.id.et_numero_tarjeta);
        EditText etVencimiento = findViewById(R.id.et_vencimiento);
        EditText etCvv = findViewById(R.id.et_cvv);

        final com.example.proyecto_iotelito.data.TarjetaSimulada tarjeta;
        try {
            tarjeta = com.example.proyecto_iotelito.data.TarjetaSimulada.validar(
                    etNumero.getText().toString(), etVencimiento.getText().toString(),
                    etCvv.getText().toString(), java.time.YearMonth.now(java.time.ZoneId.of("America/Lima")));
        } catch (IllegalArgumentException error) {
            // El error va en rojo debajo del campo que lo causó (número, vencimiento o código).
            String mensaje = error.getMessage() == null ? "" : error.getMessage();
            String minusculas = mensaje.toLowerCase(java.util.Locale.ROOT);
            EditText campo = minusculas.contains("vencimiento") ? etVencimiento
                    : minusculas.contains("código") ? etCvv : etNumero;
            com.example.proyecto_iotelito.ui.common.ErrorCampo.mostrar(campo, mensaje);
            campo.requestFocus();
            return;
        }

        if (hotel == null) return;
        TextView tvError = findViewById(R.id.tv_error_reserva);
        View btnVolverInicioError = findViewById(R.id.btn_volver_inicio_error);
        tvError.setVisibility(View.GONE);
        btnVolverInicioError.setVisibility(View.GONE);
        String codigo = String.format(Locale.getDefault(), "IOT-%04d-%04d",
                hotel.id, new Random().nextInt(9000) + 1000);

        findViewById(R.id.btn_confirmar_reserva).setEnabled(false);
        ReservaRepository repository = ReservaRepository.getInstance(this);
        String nombreCliente = com.example.proyecto_iotelito.data.PerfilRepository.cargar(this).name;
        com.example.proyecto_iotelito.data.ClientLocalTasks.runWithError(this, this, () -> {
        Hotel current = com.example.proyecto_iotelito.data.HotelCatalogRepository.buscar(this, hotel.id);
        if (current == null || !current.active || !current.hasInventory) {
            throw new IllegalArgumentException("El hotel ya no tiene disponibilidad para reservar.");
        }
        return repository.agregarReserva(
                hotel,
                bookingSelection.fechaEntrada(),
                bookingSelection.fechaSalida(),
                bookingSelection.textoHuespedes(this),
                total,
                codigo,
                opcionHabitaciones.resumenTipos(),
                opcionHabitaciones.resumenCodigos(),
                opcionHabitaciones.habitaciones().stream()
                        .map(habitacion -> habitacion.id)
                        .collect(java.util.stream.Collectors.toList()), tarjeta, nombreCliente);
        }, reserva -> {

        findViewById(R.id.btn_confirmar_reserva).setEnabled(false);

        Intent intent = new Intent(this, ReservaConfirmadaActivity.class);
        intent.putExtra(ReservaConfirmadaActivity.EXTRA_HOTEL_ID, hotel.id);
        intent.putExtra(ReservaConfirmadaActivity.EXTRA_TOTAL, total);
        intent.putExtra(ReservaConfirmadaActivity.EXTRA_CODIGO, codigo);
        intent.putExtra(ReservaConfirmadaActivity.EXTRA_RESERVA_ID, reserva.id);
        intent.putExtra(OpcionesHabitacionesActivity.EXTRA_OPCION, opcionHabitaciones);
        bookingSelection.putInto(intent);
        startActivity(intent);
        finish();
        }, error -> {
            findViewById(R.id.btn_confirmar_reserva).setEnabled(true);
            String mensaje = error instanceof IllegalArgumentException && error.getMessage() != null
                    ? error.getMessage()
                    : "No se pudo registrar la reserva. Revisa tu conexión e intenta nuevamente.";
            tvError.setText(mensaje);
            tvError.setVisibility(View.VISIBLE);
            btnVolverInicioError.setVisibility(View.VISIBLE);
            ScrollView scroll = findViewById(R.id.scroll_confirmacion);
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private String formatMoney(double amount) {
        return "S/ " + String.format(Locale.US, "%,.0f", amount);
    }
}
