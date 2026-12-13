package com.example.proyecto_iotelito.ui.booking;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.proyecto_iotelito.MainActivity;
import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.model.OpcionHabitaciones;
import com.example.proyecto_iotelito.model.hoteladmin.Habitacion;
import com.example.proyecto_iotelito.ui.hoteles.ListaHotelesActivity;

import java.util.Collections;
import java.util.List;

/** Lista las habitaciones o combinaciones que cubren la cantidad de huéspedes. */
public class OpcionesHabitacionesActivity extends AppCompatActivity {

    public static final String EXTRA_HOTEL_ID = "extra_hotel_id";
    public static final String EXTRA_OPCION = "extra_opcion_habitaciones";
    public static final String EXTRA_MODO_CATALOGO = "extra_modo_catalogo";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_opciones_habitaciones);

        int hotelId = getIntent().getIntExtra(EXTRA_HOTEL_ID, 1);
        com.example.proyecto_iotelito.data.ClientDataLoader.hotel(this, hotelId, hotel -> {
        boolean modoReserva = BookingSelection.isPresent(getIntent());
        BookingSelection seleccion = modoReserva ? BookingSelection.from(getIntent()) : null;

        View subHeader = findViewById(R.id.sub_header);
        subHeader.findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        ((TextView) subHeader.findViewById(R.id.tv_title)).setText(modoReserva
                ? R.string.titulo_opciones_habitaciones : R.string.titulo_catalogo_habitaciones);
        ((TextView) findViewById(R.id.tv_hotel_opciones)).setText(hotel.name);
        TextView busqueda = findViewById(R.id.tv_busqueda_opciones);
        TextView explicacion = findViewById(R.id.tv_explicacion_opciones);
        if (modoReserva) {
            busqueda.setText(getString(R.string.resumen_busqueda_habitaciones,
                    seleccion.textoHuespedes(this), seleccion.textoFechas()));
            explicacion.setText(R.string.opciones_explicacion);
        } else {
            busqueda.setText(R.string.catalogo_habitaciones_subtitulo);
            explicacion.setText(R.string.catalogo_habitaciones_explicacion);
        }

        findViewById(R.id.btn_ver_todos_hoteles).setOnClickListener(v -> irATodosLosHoteles());
        findViewById(R.id.btn_volver_inicio_opciones).setOnClickListener(v -> irAlInicio());

        List<Habitacion> inventory = com.example.proyecto_iotelito.data.InventarioCliente.habitaciones(hotel);
        View layoutSinOpciones = findViewById(R.id.layout_sin_opciones);
        View accionesSinOpciones = findViewById(R.id.acciones_sin_opciones);
        java.util.function.Consumer<List<OpcionHabitaciones>> mostrarOpciones = disponibles -> {
        RecyclerView recyclerView = findViewById(R.id.rv_opciones_habitaciones);
        TextView vacio = findViewById(R.id.tv_sin_opciones);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(new OpcionHabitacionesAdapter(
                hotelId,
                modoReserva ? seleccion.noches() : 0,
                modoReserva,
                disponibles,
                opcion -> abrirDetalle(hotelId, seleccion, opcion, !modoReserva)));

        boolean sinOpciones = disponibles.isEmpty();
        layoutSinOpciones.setVisibility(sinOpciones ? View.VISIBLE : View.GONE);
        accionesSinOpciones.setVisibility(sinOpciones ? View.VISIBLE : View.GONE);
        vacio.setText(modoReserva
                ? R.string.sin_combinaciones_habitaciones : R.string.sin_habitaciones_disponibles);
        recyclerView.setVisibility(sinOpciones ? View.GONE : View.VISIBLE);
        };
        if (!hotel.active || !hotel.hasInventory) {
            mostrarOpciones.accept(Collections.emptyList());
        } else if (modoReserva) {
            Runnable consultar = () -> {
                TextView estado = findViewById(R.id.tv_sin_opciones);
                estado.setText(R.string.consultando_disponibilidad);
                layoutSinOpciones.setVisibility(View.VISIBLE);
                accionesSinOpciones.setVisibility(View.GONE);
                estado.setOnClickListener(null);
                findViewById(R.id.rv_opciones_habitaciones).setVisibility(View.GONE);
                com.example.proyecto_iotelito.data.ClientLocalTasks.runWithError(this, this,
                        () -> com.example.proyecto_iotelito.data.ReservaRepository.getInstance(this)
                                .opcionesDisponibles(hotel, seleccion.fechaEntrada(),
                                        seleccion.fechaSalida(), seleccion.adultos, seleccion.ninos),
                        mostrarOpciones, error -> {
                            estado.setText(error instanceof IllegalArgumentException
                                    ? error.getMessage() : getString(R.string.error_disponibilidad_reintentar));
                            accionesSinOpciones.setVisibility(View.VISIBLE);
                            estado.setOnClickListener(v -> recreate());
                        });
            };
            consultar.run();
        } else {
            mostrarOpciones.accept(com.example.proyecto_iotelito.data.InventarioCliente.individuales(inventory));
        }
        });
    }

    private void irAlInicio() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.putExtra(MainActivity.EXTRA_OPEN_TAB, R.id.nav_explorar);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }

    private void irATodosLosHoteles() {
        Intent inicio = new Intent(this, MainActivity.class);
        inicio.putExtra(MainActivity.EXTRA_OPEN_TAB, R.id.nav_explorar);
        inicio.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Intent lista = new Intent(this, ListaHotelesActivity.class);
        startActivities(new Intent[]{inicio, lista});
        finish();
    }

    private void abrirDetalle(int hotelId, BookingSelection seleccion,
                              OpcionHabitaciones opcion, boolean modoCatalogo) {
        Intent intent = new Intent(this, DetalleHabitacionActivity.class);
        intent.putExtra(DetalleHabitacionActivity.EXTRA_HOTEL_ID, hotelId);
        intent.putExtra(EXTRA_OPCION, opcion);
        intent.putExtra(EXTRA_MODO_CATALOGO, modoCatalogo);
        if (seleccion != null) seleccion.putInto(intent);
        startActivity(intent);
    }
}
