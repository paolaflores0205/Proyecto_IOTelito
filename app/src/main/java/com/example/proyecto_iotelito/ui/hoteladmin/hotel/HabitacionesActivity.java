package com.example.proyecto_iotelito.ui.hoteladmin.hotel;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelAdminRepository;
import com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelOperations;
import com.example.proyecto_iotelito.data.hoteladmin.OcupacionHabitaciones;
import com.example.proyecto_iotelito.model.hoteladmin.ReservaAdmin;
import com.example.proyecto_iotelito.data.SessionRepository;
import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.HotelAdminSampleData;
import com.example.proyecto_iotelito.data.hoteladmin.HotelAdminLocalStore;
import com.example.proyecto_iotelito.databinding.ActivityHoteladminHabitacionesBinding;
import com.example.proyecto_iotelito.model.hoteladmin.Habitacion;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Lista de habitaciones del hotel (adm-habitaciones), agrupada por tipo y con la
 * ocupación de hoy según las reservas. Permite editar y eliminar cada una y agregar
 * nuevas mediante el FAB. La lista se refresca en onResume para reflejar los cambios
 * hechos en el formulario.
 */
public class HabitacionesActivity extends AppCompatActivity {

    private ActivityHoteladminHabitacionesBinding binding;
    private HabitacionesAdapter adapter;
    private FirebaseHotelAdminRepository remote;
    private boolean remoteReady;
    /** Últimos datos recibidos; la lista se vuelve a pintar cuando cambia cualquiera de los dos. */
    private List<Habitacion> habitacionesActuales = new ArrayList<>();
    /** Reservas del hotel; null mientras cargan o si no se pudieron leer. */
    @Nullable private List<ReservaAdmin> reservasHotel;
    private boolean errorReservas;
    private static final String ESTADO_SECCIONES_ABIERTAS = "secciones_abiertas";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!com.example.proyecto_iotelito.ui.hoteladmin.HotelAdminAccessGuard.allow(this)) return;
        binding = ActivityHoteladminHabitacionesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.tvTitle.setText(R.string.hoteladmin_titulo_habitaciones);
        binding.toolbar.ivBack.setOnClickListener(v -> finish());

        binding.tvFiltrar.setVisibility(android.view.View.GONE);

        binding.fabAdd.setOnClickListener(v -> abrirFormulario(-1));
        adapter = new HabitacionesAdapter(new HabitacionesAdapter.OnHabitacionActionListener() {
            @Override public void onEditar(Habitacion habitacion) { abrirFormulario(habitacion.id); }
            @Override public void onEliminar(Habitacion habitacion) { confirmarEliminar(habitacion); }
        });
        if (savedInstanceState != null) {
            adapter.setSeccionesAbiertas(savedInstanceState.getStringArrayList(ESTADO_SECCIONES_ABIERTAS));
        }
        binding.rvHabitaciones.setLayoutManager(new LinearLayoutManager(this));
        binding.rvHabitaciones.setAdapter(adapter);
        if (FirebaseHotelAdminRepository.remote(this)) {
            remote = new FirebaseHotelAdminRepository(this);
            binding.fabAdd.setEnabled(false);
            remote.observe("rooms", Habitacion.class).observe(this, state -> {
                remoteReady = !state.loading && state.error == null;
                binding.fabAdd.setEnabled(remoteReady);
                renderList(state.data);
                if (!remoteReady) {
                    binding.tvSinHabitaciones.setVisibility(View.VISIBLE);
                    binding.tvSinHabitaciones.setText(state.error == null ? getString(R.string.hoteladmin_cargando_remoto) : state.error);
                } else binding.tvSinHabitaciones.setText(R.string.hoteladmin_sin_habitaciones);
            });
            observarReservas();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (adapter != null) outState.putStringArrayList(ESTADO_SECCIONES_ABIERTAS, adapter.getSeccionesAbiertas());
    }

    /** Las reservas del hotel dicen qué habitaciones tienen un huésped hoy. */
    private void observarReservas() {
        FirebaseHotelOperations operaciones;
        try {
            operaciones = new FirebaseHotelOperations(this);
        } catch (IllegalStateException sinSesionAdmin) {
            return; // HotelAdminAccessGuard ya cierra la pantalla en este caso
        }
        operaciones.reservations().observe(this, state -> {
            if (state.loading) return;
            errorReservas = state.error != null;
            reservasHotel = errorReservas ? null : new ArrayList<>(state.rows);
            pintar();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null && remote == null) renderList();
    }

    private void renderList() {
        renderList(HotelAdminSampleData.habitaciones());
    }

    private void renderList(List<Habitacion> habitaciones) {
        habitacionesActuales = new ArrayList<>(habitaciones);
        pintar();
    }

    private void pintar() {
        List<Habitacion> habitaciones = habitacionesActuales;
        Map<Integer, OcupacionHabitaciones.Estado> ocupacion = reservasHotel == null
                ? null : OcupacionHabitaciones.ocupacion(reservasHotel, habitaciones);

        String listado = getResources().getQuantityString(
                R.plurals.hoteladmin_listado_habitaciones, habitaciones.size(), habitaciones.size());
        if (ocupacion != null && !ocupacion.isEmpty() && !habitaciones.isEmpty()) {
            int conHuesped = 0;
            for (Habitacion habitacion : habitaciones) if (ocupacion.containsKey(habitacion.id)) conHuesped++;
            if (conHuesped > 0) listado += " · " + getResources().getQuantityString(
                    R.plurals.hoteladmin_ocupadas_hoy, conHuesped, conHuesped);
        } else if (errorReservas && !habitaciones.isEmpty()) {
            listado += " · " + getString(R.string.hoteladmin_ocupacion_no_disponible);
        }
        binding.tvListado.setText(listado);

        adapter.setHabitaciones(habitaciones, ocupacion);
        binding.tvSinHabitaciones.setVisibility(habitaciones.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void abrirFormulario(int habitacionId) {
        if (remote != null && !remoteReady) return;
        Intent intent = new Intent(this, FormularioHabitacionActivity.class);
        if (habitacionId != -1) {
            intent.putExtra(FormularioHabitacionActivity.EXTRA_HABITACION_ID, habitacionId);
        }
        startActivity(intent);
    }

    private void confirmarEliminar(Habitacion habitacion) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.hoteladmin_eliminar)
                .setMessage(remote != null ? R.string.hoteladmin_archivar_habitacion : R.string.hoteladmin_confirmar_eliminar_hab_msg)
                .setNegativeButton(R.string.btn_cancelar, null)
                .setPositiveButton(R.string.hoteladmin_eliminar, (dialog, which) -> {
                    if (remote != null) {
                        if (!remoteReady) return;
                        remote.archiveRoom(habitacion.id, error -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(this, error == null ? getString(R.string.hoteladmin_habitacion_eliminada) : error, Toast.LENGTH_LONG).show();
                        });
                        return;
                    }
                    HotelAdminLocalStore.get(this).deleteHabitacion(habitacion.id, error -> {
                        if (error != null) {
                            Toast.makeText(this, R.string.hoteladmin_error_guardado_local,
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        List<Habitacion> habitaciones = HotelAdminSampleData.habitaciones();
                        habitaciones.removeIf(item -> item.id == habitacion.id);
                        renderList();
                        Toast.makeText(this, R.string.hoteladmin_habitacion_eliminada,
                                Toast.LENGTH_SHORT).show();
                    });
                })
                .show();
    }
}
