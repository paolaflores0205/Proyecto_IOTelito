package com.example.proyecto_iotelito.ui.hoteladmin.reservas;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.HotelAdminSampleData;
import com.example.proyecto_iotelito.databinding.ActivityHoteladminEstadoTaxiBinding;
import com.example.proyecto_iotelito.model.hoteladmin.ServicioTaxi;

/** Pantalla adm-estado-taxi con los cinco estados definidos por el proyecto. */
public class EstadoTaxiActivity extends AppCompatActivity {
    public static final String EXTRA_RESERVA_ID = "extra_reserva_id";
    public static final String EXTRA_HUESPED = "extra_huesped";
    public static final String EXTRA_HABITACION = "extra_habitacion";

    private ActivityHoteladminEstadoTaxiBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHoteladminEstadoTaxiBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbar.tvTitle.setText(R.string.hoteladmin_taxi_titulo);
        binding.toolbar.ivBack.setOnClickListener(v -> finish());
        int reservaId = getIntent().getIntExtra(EXTRA_RESERVA_ID, -1);
        if (com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelAdminRepository.remote(this) && reservaId > 0) {
            if (!com.example.proyecto_iotelito.ui.hoteladmin.HotelAdminAccessGuard.allow(this)) return;
            iniciarRemoto(reservaId);
            return;
        }
        mostrarTaxiDemo();
    }

    private void iniciarRemoto(int reservaId) {
        String huesped = getIntent().getStringExtra(EXTRA_HUESPED);
        String habitacion = getIntent().getStringExtra(EXTRA_HABITACION);
        binding.tvHuesped.setText(huesped == null || huesped.trim().isEmpty() ? "Huésped · #" + reservaId : huesped);
        binding.tvHabitacion.setText(habitacion == null ? "" : habitacion);
        binding.tvDestino.setText("Consultando servicio de taxi…");
        binding.tvConductor.setText("Consultando…");
        binding.tvVehiculo.setText("");
        binding.tvPlaca.setText("");
        binding.tvTelefono.setText("");
        binding.tvRating.setText("");
        binding.btnContactar.setVisibility(android.view.View.GONE);
        binding.btnLlamarConductor.setVisibility(android.view.View.GONE);
        binding.btnVerReserva.setOnClickListener(v -> {
            Intent intent = new Intent(this, CobroCheckoutActivity.class);
            intent.putExtra(CobroCheckoutActivity.EXTRA_RESERVA_ID, reservaId);
            startActivity(intent);
        });
        com.example.proyecto_iotelito.data.taxiapi.TaxiApi api;
        try {
            api = com.example.proyecto_iotelito.data.taxiapi.TaxiApis.get(this);
        } catch (RuntimeException error) {
            binding.tvEstadoActual.setText(com.example.proyecto_iotelito.data.taxiapi.TaxiTasks.message(error));
            return;
        }
        com.example.proyecto_iotelito.data.taxiapi.TaxiTasks.poll(this, 5000, () -> {
            try {
                return api.verServicio(reservaId);
            } catch (com.example.proyecto_iotelito.data.taxiapi.TaxiApiException notFound) {
                if (notFound.status == 404) return null;
                throw notFound;
            }
        }, servicio -> {
            if (servicio == null) {
                binding.tvDestino.setText("—");
                binding.tvConductor.setText("Sin solicitud de taxi");
                binding.tvVehiculo.setText("");
                binding.tvPlaca.setText("");
                binding.tvTelefono.setText("");
                binding.tvRating.setText("");
                binding.btnLlamarConductor.setVisibility(android.view.View.GONE);
                binding.tvEstadoActual.setText(R.string.hoteladmin_taxi_sin_solicitud);
                pintarPasos(-1);
                return;
            }
            mostrarTaxiRemoto(servicio);
        }, error -> binding.tvEstadoActual.setText(error));
    }

    private void mostrarTaxiRemoto(org.json.JSONObject s) {
        String clienteNombre = s.optString("clienteNombre", "");
        if (!clienteNombre.isEmpty()) binding.tvHuesped.setText(clienteNombre);
        org.json.JSONObject aeropuerto = s.optJSONObject("aeropuerto");
        binding.tvDestino.setText(aeropuerto == null ? "Aeropuerto" : aeropuerto.optString("nombre", "Aeropuerto"));
        org.json.JSONObject driver = s.optJSONObject("taxista");
        if (driver == null) {
            binding.tvConductor.setText("Pendiente de asignación");
            binding.tvRating.setText("");
            binding.tvVehiculo.setText("Esperando que un taxista acepte el pedido");
            binding.tvPlaca.setText("");
            binding.tvTelefono.setText("");
            binding.btnLlamarConductor.setVisibility(android.view.View.GONE);
        } else {
            String nombre = (driver.optString("nombres") + " " + driver.optString("apellidos")).trim();
            binding.tvConductor.setText(nombre.isEmpty() ? "Taxista asignado" : nombre);
            binding.tvRating.setText(getString(R.string.hoteladmin_taxi_rating, driver.optDouble("calificacion", 0)));
            org.json.JSONObject car = driver.optJSONObject("vehiculo");
            if (car != null) {
                binding.tvVehiculo.setText((car.optString("marca") + " " + car.optString("modelo")
                        + (car.optString("color").isEmpty() ? "" : " · " + car.optString("color"))).trim());
                binding.tvPlaca.setText(car.optString("placa"));
            }
            String tel = driver.optString("telefono", "").trim();
            binding.tvTelefono.setText(tel);
            binding.btnLlamarConductor.setVisibility(tel.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
            if (!tel.isEmpty()) binding.btnLlamarConductor.setOnClickListener(v -> llamar(tel));
        }
        String estado = s.optString("estado", "SOLICITADO");
        int actual = indiceEstado(estado);
        pintarPasos(actual);
        TextView[] estados = {binding.tvSolicitado, binding.tvAsignado, binding.tvEnCamino,
                binding.tvEnTraslado, binding.tvFinalizado};
        binding.tvEstadoActual.setText(getString(R.string.hoteladmin_taxi_estado_actual,
                actual >= 0 ? estados[actual].getText() : estado));
    }

    private int indiceEstado(String estado) {
        switch (estado) {
            case "SOLICITADO": return 0;
            case "ASIGNADO": return 1;
            case "EN_CAMINO": return 2;
            case "EN_TRASLADO": return 3;
            case "FINALIZADO": return 4;
            default: return 0;
        }
    }

    private void pintarPasos(int actual) {
        TextView[] estados = {binding.tvSolicitado, binding.tvAsignado, binding.tvEnCamino,
                binding.tvEnTraslado, binding.tvFinalizado};
        for (int i = 0; i < estados.length; i++) {
            boolean alcanzado = actual >= 0 && i <= actual;
            estados[i].setTextColor(ContextCompat.getColor(this,
                    alcanzado ? R.color.io_teal : R.color.io_text_muted));
            estados[i].setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this,
                    i == actual ? R.color.io_info_bg : R.color.io_surface)));
            estados[i].setTypeface(null, i == actual ? android.graphics.Typeface.BOLD
                    : android.graphics.Typeface.NORMAL);
        }
    }

    private void mostrarTaxiDemo() {
        ServicioTaxi taxi = HotelAdminSampleData.taxiActivo();
        binding.tvHuesped.setText(taxi.huespedNombre);
        binding.tvHabitacion.setText(taxi.habitacion);
        binding.tvDestino.setText(taxi.destino);
        binding.tvConductor.setText(taxi.conductor);
        binding.tvVehiculo.setText(taxi.vehiculo);
        binding.tvPlaca.setText(taxi.placa);
        binding.tvTelefono.setText(taxi.telefono);
        binding.tvRating.setText(getString(R.string.hoteladmin_taxi_rating, taxi.rating));
        int actual = taxi.estado.ordinal();
        pintarPasos(actual);
        TextView[] estados = {binding.tvSolicitado, binding.tvAsignado, binding.tvEnCamino,
                binding.tvEnTraslado, binding.tvFinalizado};
        binding.tvEstadoActual.setText(getString(R.string.hoteladmin_taxi_estado_actual,
                estados[actual].getText()));
        binding.btnContactar.setOnClickListener(v -> llamar(taxi.huespedTelefono));
        binding.btnLlamarConductor.setOnClickListener(v -> llamar(taxi.telefono));
        binding.btnVerReserva.setOnClickListener(v -> {
            Intent intent = new Intent(this, CobroCheckoutActivity.class);
            intent.putExtra(CobroCheckoutActivity.EXTRA_RESERVA_ID, 101);
            startActivity(intent);
        });
    }

    /** Abre el marcador del teléfono (huésped o conductor). */
    private void llamar(String telefono) {
        startActivity(new Intent(Intent.ACTION_DIAL,
                Uri.parse("tel:" + telefono.replace(" ", ""))));
    }
}
