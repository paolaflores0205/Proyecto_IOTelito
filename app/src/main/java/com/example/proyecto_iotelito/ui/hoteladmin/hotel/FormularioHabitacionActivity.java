package com.example.proyecto_iotelito.ui.hoteladmin.hotel;

import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelAdminRepository;
import com.example.proyecto_iotelito.data.SessionRepository;
import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.HotelAdminSampleData;
import com.example.proyecto_iotelito.data.hoteladmin.HotelAdminLocalStore;
import com.example.proyecto_iotelito.databinding.ActivityHoteladminFormularioHabitacionBinding;
import com.example.proyecto_iotelito.model.hoteladmin.Habitacion;

import java.util.List;
import java.util.Locale;

/**
 * Formulario para registrar o editar una habitación (adm-formulario-habitacion).
 * Si recibe {@link #EXTRA_HABITACION_ID} funciona en modo edición (precarga los
 * datos); si no, crea una nueva. Guarda en Room y actualiza la lista en memoria.
 */
public class FormularioHabitacionActivity extends AppCompatActivity {

    public static final String EXTRA_HABITACION_ID = "extra_habitacion_id";

    private ActivityHoteladminFormularioHabitacionBinding binding;
    private int habitacionId = -1;
    private FirebaseHotelAdminRepository remote;
    private Habitacion remoteOriginal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!com.example.proyecto_iotelito.ui.hoteladmin.HotelAdminAccessGuard.allow(this)) return;
        binding = ActivityHoteladminFormularioHabitacionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Lista modificable: si la habitación tiene un tipo que no está en el catálogo
        // (por ejemplo "Suite Familiar"), precargar() lo agrega en vez de cambiarlo.
        ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                new java.util.ArrayList<>(java.util.Arrays.asList(
                        getResources().getTextArray(R.array.hoteladmin_tipos_habitacion))));
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        binding.spTipo.setAdapter(adapter);

        binding.toolbar.ivBack.setOnClickListener(v -> finish());
        // Las habitaciones no llevan foto propia (el plan pide tipo, capacidad, área y precio).
        binding.boxFoto.setVisibility(android.view.View.GONE);

        if (FirebaseHotelAdminRepository.remote(this)) remote = new FirebaseHotelAdminRepository(this);
        habitacionId = getIntent().getIntExtra(EXTRA_HABITACION_ID, -1);
        if (habitacionId != -1) {
            binding.toolbar.tvTitle.setText(R.string.hoteladmin_titulo_editar_habitacion);
            if (remote == null) precargar(HotelAdminSampleData.habitacion(habitacionId), adapter);
            else {
                binding.btnGuardar.setEnabled(false);
                remote.loadRoom(habitacionId, room -> {
                    if (isFinishing() || isDestroyed()) return;
                    remoteOriginal = room; precargar(room, adapter); binding.btnGuardar.setEnabled(true);
                }, error -> { if (!isFinishing()) { Toast.makeText(this, error, Toast.LENGTH_LONG).show(); finish(); } });
            }
        } else {
            binding.toolbar.tvTitle.setText(R.string.hoteladmin_titulo_nueva_habitacion);
        }

        binding.btnGuardar.setOnClickListener(v -> guardar());
    }

    private void precargar(Habitacion h, ArrayAdapter<CharSequence> adapter) {
        int pos = posicionTipo(adapter, h.tipo);
        if (pos < 0 && h.tipo != null && !h.tipo.trim().isEmpty()) {
            adapter.insert(h.tipo.trim(), 0);
            pos = 0;
        }
        if (pos >= 0) binding.spTipo.setSelection(pos);
        binding.etCodigo.setText(h.nombreCodigo);
        binding.etArea.setText(String.valueOf(h.areaM2));
        binding.etAdultos.setText(String.valueOf(h.adultos));
        binding.etNinos.setText(String.valueOf(h.ninos));
        binding.etPrecio.setText(String.format(Locale.US, "%.2f", h.precioNoche));
        binding.etDescripcion.setText(h.descripcion);
        binding.swDisponible.setChecked(h.disponible);
    }

    private void guardar() {
        String codigo = binding.etCodigo.getText().toString().trim();
        String areaStr = binding.etArea.getText().toString().trim();
        String precioStr = binding.etPrecio.getText().toString().trim();

        // Cada error en rojo debajo de su campo; Firestore exige los mismos límites.
        java.util.Map<String, String> errores = com.example.proyecto_iotelito.data.hoteladmin.InventarioValidacion.habitacion(
                codigo, areaStr, binding.etAdultos.getText().toString(), binding.etNinos.getText().toString(),
                precioStr, binding.etDescripcion.getText().toString());
        boolean valido = com.example.proyecto_iotelito.ui.common.ErrorCampo.aplicar(binding.etCodigo, errores.get("codigo"));
        valido &= com.example.proyecto_iotelito.ui.common.ErrorCampo.aplicar(binding.etArea, errores.get("area"));
        valido &= com.example.proyecto_iotelito.ui.common.ErrorCampo.aplicar(binding.etAdultos, errores.get("adultos"));
        valido &= com.example.proyecto_iotelito.ui.common.ErrorCampo.aplicar(binding.etNinos, errores.get("ninos"));
        valido &= com.example.proyecto_iotelito.ui.common.ErrorCampo.aplicar(binding.etPrecio, errores.get("precio"));
        valido &= com.example.proyecto_iotelito.ui.common.ErrorCampo.aplicar(binding.etDescripcion, errores.get("descripcion"));
        if (!valido) {
            return;
        }

        String tipo = binding.spTipo.getSelectedItem().toString();
        int area = parseInt(areaStr, 0);
        int adultos = parseInt(binding.etAdultos.getText().toString().trim(), 1);
        int ninos = parseInt(binding.etNinos.getText().toString().trim(), 0);
        double precio = parseDouble(precioStr);
        String descripcion = binding.etDescripcion.getText().toString().trim();
        boolean disponible = binding.swDisponible.isChecked();

        if (remote != null) {
            if (habitacionId != -1 && remoteOriginal == null) return;
            Habitacion room = new Habitacion(habitacionId == -1 ? FirebaseHotelAdminRepository.newId() : habitacionId,
                    remote.hotelId, tipo, codigo, area, adultos, ninos, precio, descripcion,
                    R.drawable.superadmin_hotel_sol, disponible);
            binding.btnGuardar.setEnabled(false);
            remote.saveRoom(room, habitacionId == -1, error -> {
                if (isFinishing() || isDestroyed()) return;
                binding.btnGuardar.setEnabled(true);
                if (error != null) { Toast.makeText(this, error, Toast.LENGTH_LONG).show(); return; }
                Toast.makeText(this, R.string.hoteladmin_habitacion_guardada, Toast.LENGTH_SHORT).show(); finish();
            });
            return;
        }
        Habitacion guardada;
        if (habitacionId != -1) {
            Habitacion actual = HotelAdminSampleData.habitacion(habitacionId);
            guardada = new Habitacion(habitacionId, actual.hotelId, tipo, codigo, area,
                    adultos, ninos, precio, descripcion, actual.fotoRes, disponible);
        } else {
            int nuevoId = HotelAdminSampleData.nextHabitacionId();
            guardada = new Habitacion(nuevoId, HotelAdminSampleData.HOTEL_ID, tipo, codigo,
                    area, adultos, ninos, precio, descripcion, R.drawable.superadmin_hotel_sol, disponible);
        }
        binding.btnGuardar.setEnabled(false);
        HotelAdminLocalStore.get(this).saveHabitacion(guardada, error -> {
            if (error != null) {
                binding.btnGuardar.setEnabled(true);
                Toast.makeText(this, R.string.hoteladmin_error_guardado_local, Toast.LENGTH_LONG).show();
                return;
            }
            List<Habitacion> habitaciones = HotelAdminSampleData.habitaciones();
            if (habitacionId == -1) {
                habitaciones.add(guardada);
            } else {
                for (int i = 0; i < habitaciones.size(); i++) {
                    if (habitaciones.get(i).id == habitacionId) {
                        habitaciones.set(i, guardada);
                        break;
                    }
                }
            }
            Toast.makeText(this, R.string.hoteladmin_habitacion_guardada, Toast.LENGTH_SHORT).show();
            finish();
        });
    }

    /** Busca el tipo sin distinguir mayúsculas ni espacios sobrantes. */
    private static int posicionTipo(ArrayAdapter<CharSequence> adapter, String tipo) {
        if (tipo == null) return -1;
        String buscado = tipo.trim();
        for (int i = 0; i < adapter.getCount(); i++) {
            CharSequence item = adapter.getItem(i);
            if (item != null && item.toString().equalsIgnoreCase(buscado)) return i;
        }
        return -1;
    }

    private int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private double parseDouble(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }
}
