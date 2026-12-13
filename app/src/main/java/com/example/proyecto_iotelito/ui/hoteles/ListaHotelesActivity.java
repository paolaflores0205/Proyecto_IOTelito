package com.example.proyecto_iotelito.ui.hoteles;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.FavoritosHoteles;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.ui.booking.BookingSelection;
import com.example.proyecto_iotelito.ui.explorar.CatalogoDestinos;
import com.example.proyecto_iotelito.util.ServicioIconos;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.slider.RangeSlider;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Listado completo de hoteles con buscador desplegable de ciudades estilo Booking.com
 * y un panel de filtros interactivo (favoritos, calificación, precio, servicios y orden).
 */
public class ListaHotelesActivity extends AppCompatActivity {

    private static final int SIN_ORDEN = 0;
    private static final int ORDEN_MENOR_A_MAYOR = 1;
    private static final int ORDEN_MAYOR_A_MENOR = 2;

    private final List<Hotel> todosLosHoteles = new ArrayList<>();
    private List<Hotel> catalogoActual = new ArrayList<>();
    private int consultaVersion;
    private boolean consultaPendiente;
    private Boolean conexionAnterior;
    private TextView estadoBusqueda;

    private View boxBuscarCiudad;
    private ImageView ivIconoBuscarCiudad;
    private EditText etBuscar;
    private ImageView ivLimpiarBusqueda;
    private View overlayDesplegableCiudades;
    private RecyclerView rvCiudadesSugeridas;
    private TextView tvSinCiudadesSugeridas;
    private final List<CatalogoDestinos.DestinoOpcion> ciudadesVisibles = new ArrayList<>();
    private CiudadSugeridaAdapter ciudadAdapter;
    private boolean desplegableAbierto = false;
    private boolean actualizandoTextoProgramatico = false;

    private MaterialButton btnFiltros;
    private TextView tvLimpiarFiltros;
    private TextView tvConteo;
    private RecyclerView rvHoteles;
    private HotelAdapter hotelAdapter;
    private BookingSelection bookingSelection;
    private TextView vacioView;

    private double dominioPrecioMin;
    private double dominioPrecioMax;

    private boolean soloFavoritos = false;
    private String ciudadSeleccionada = null;
    private String ciudadMostrada = "";
    private int calificacionMinima = 0;
    private double precioMinimo;
    private double precioMaximo;
    private final Set<String> serviciosSeleccionados = new LinkedHashSet<>();
    private int modoOrden = SIN_ORDEN;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_lista_hoteles);
        bookingSelection = BookingSelection.isPresent(getIntent())
                ? BookingSelection.from(getIntent()) : null;

        double[] dominio = calcularDominioPrecio();
        dominioPrecioMin = dominio[0];
        dominioPrecioMax = dominio[1];
        precioMinimo = dominioPrecioMin;
        precioMaximo = dominioPrecioMax;

        findViewById(R.id.iv_back).setOnClickListener(v -> finish());

        tvConteo = findViewById(R.id.tv_conteo);
        rvHoteles = findViewById(R.id.rv_hoteles);
        rvHoteles.setLayoutManager(new LinearLayoutManager(this));
        hotelAdapter = new HotelAdapter(HotelAdapter.TipoTarjeta.VERTICAL, hotel -> {
            Intent intent = new Intent(this, com.example.proyecto_iotelito.ui.booking.DetalleHotelActivity.class);
            intent.putExtra(com.example.proyecto_iotelito.ui.booking.DetalleHotelActivity.EXTRA_HOTEL_ID, hotel.id);
            if (bookingSelection != null) bookingSelection.putInto(intent);
            startActivity(intent);
        });
        rvHoteles.setAdapter(hotelAdapter);
        vacioView = findViewById(R.id.tv_vacio);

        tvLimpiarFiltros = findViewById(R.id.tv_limpiar_filtros);
        tvLimpiarFiltros.setOnClickListener(v -> limpiarFiltros());

        btnFiltros = findViewById(R.id.btn_filtros);
        btnFiltros.setOnClickListener(v -> {
            cerrarDesplegableCiudades(true);
            mostrarFiltros();
        });

        configurarBuscadorCiudades();

        estadoBusqueda = findViewById(R.id.tv_estado_disponibilidad);
        new com.example.proyecto_iotelito.data.ConexionCliente(this).observe(this, online -> {
            boolean reconectado = Boolean.FALSE.equals(conexionAnterior) && online;
            conexionAnterior = online;
            if (!online) mostrarSinConexion();
            else if (reconectado) consultarDisponibilidad();
        });
        com.example.proyecto_iotelito.data.HotelCatalogRepository.observar(this).observe(this, hoteles -> {
            catalogoActual = new ArrayList<>(hoteles);
            consultarDisponibilidad();
        });
    }

    private void configurarBuscadorCiudades() {
        boxBuscarCiudad = findViewById(R.id.box_buscar_ciudad);
        ivIconoBuscarCiudad = findViewById(R.id.iv_icono_buscar_ciudad);
        etBuscar = findViewById(R.id.et_buscar);
        ivLimpiarBusqueda = findViewById(R.id.iv_limpiar_busqueda);
        overlayDesplegableCiudades = findViewById(R.id.overlay_desplegable_ciudades);
        rvCiudadesSugeridas = findViewById(R.id.rv_ciudades_sugeridas);
        tvSinCiudadesSugeridas = findViewById(R.id.tv_sin_ciudades_sugeridas);

        rvCiudadesSugeridas.setLayoutManager(new LinearLayoutManager(this));
        ciudadAdapter = new CiudadSugeridaAdapter(ciudadesVisibles, this::seleccionarCiudadDesdeDesplegable);
        rvCiudadesSugeridas.setAdapter(ciudadAdapter);

        ivIconoBuscarCiudad.setOnClickListener(v -> {
            if (desplegableAbierto) {
                cerrarDesplegableCiudades(true);
            } else {
                etBuscar.requestFocus();
                abrirDesplegableCiudades();
            }
        });

        overlayDesplegableCiudades.setOnClickListener(v -> cerrarDesplegableCiudades(true));
        findViewById(R.id.card_desplegable_ciudades).setOnClickListener(v -> { /* absorbe el toque */ });

        etBuscar.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                abrirDesplegableCiudades();
            }
        });
        etBuscar.setOnClickListener(v -> abrirDesplegableCiudades());

        etBuscar.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (actualizandoTextoProgramatico) return;
                String texto = s.toString();
                actualizarVisibilidadLimpiarBusqueda(texto);
                if (!desplegableAbierto) {
                    abrirDesplegableCiudades();
                } else {
                    actualizarSugerenciasCiudades(texto);
                }
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });

        etBuscar.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                if (!ciudadesVisibles.isEmpty()) {
                    seleccionarCiudadDesdeDesplegable(ciudadesVisibles.get(0));
                } else {
                    cerrarDesplegableCiudades(true);
                }
                return true;
            }
            return false;
        });

        ivLimpiarBusqueda.setOnClickListener(v -> {
            ciudadSeleccionada = null;
            ciudadMostrada = "";
            setTextoBuscador("");
            if (desplegableAbierto) {
                actualizarSugerenciasCiudades("");
            } else {
                ocultarTeclado();
            }
            aplicarFiltros();
        });
    }

    private void abrirDesplegableCiudades() {
        desplegableAbierto = true;
        boxBuscarCiudad.setBackgroundResource(R.drawable.bg_search_active);
        ivIconoBuscarCiudad.setImageResource(R.drawable.ic_arrow_back);
        ivIconoBuscarCiudad.setImageTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.io_text_primary)));
        overlayDesplegableCiudades.setVisibility(View.VISIBLE);
        String textoActual = etBuscar.getText().toString();
        // Si ya había una ciudad seleccionada exacta, mostrar todas las ciudades para facilitar cambiar
        String filtro = textoActual.equals(ciudadMostrada) ? "" : textoActual;
        actualizarSugerenciasCiudades(filtro);
        actualizarVisibilidadLimpiarBusqueda(textoActual);
    }

    private void cerrarDesplegableCiudades(boolean restaurarTextoSeleccionado) {
        desplegableAbierto = false;
        boxBuscarCiudad.setBackgroundResource(R.drawable.bg_input_field);
        ivIconoBuscarCiudad.setImageResource(R.drawable.ic_search);
        ivIconoBuscarCiudad.setImageTintList(
                ColorStateList.valueOf(ContextCompat.getColor(this, R.color.io_text_muted)));
        overlayDesplegableCiudades.setVisibility(View.GONE);
        if (restaurarTextoSeleccionado) {
            setTextoBuscador(ciudadMostrada);
        }
        etBuscar.clearFocus();
        ocultarTeclado();
    }

    private void seleccionarCiudadDesdeDesplegable(CatalogoDestinos.DestinoOpcion opcion) {
        ciudadSeleccionada = opcion.titulo;
        ciudadMostrada = opcion.valorSeleccionado;
        setTextoBuscador(ciudadMostrada);
        cerrarDesplegableCiudades(false);
        aplicarFiltros();
    }

    private void actualizarSugerenciasCiudades(String query) {
        List<CatalogoDestinos.DestinoOpcion> todas = CatalogoDestinos.construirSoloCiudades(todosLosHoteles);
        ciudadesVisibles.clear();
        ciudadesVisibles.addAll(CatalogoDestinos.filtrar(todas, query));
        ciudadAdapter.notifyDataSetChanged();
        boolean vacio = ciudadesVisibles.isEmpty();
        rvCiudadesSugeridas.setVisibility(vacio ? View.GONE : View.VISIBLE);
        tvSinCiudadesSugeridas.setVisibility(vacio ? View.VISIBLE : View.GONE);
    }

    private void setTextoBuscador(String texto) {
        actualizandoTextoProgramatico = true;
        etBuscar.setText(texto);
        if (!texto.isEmpty()) {
            etBuscar.setSelection(texto.length());
        }
        actualizandoTextoProgramatico = false;
        actualizarVisibilidadLimpiarBusqueda(texto);
    }

    private void actualizarVisibilidadLimpiarBusqueda(String texto) {
        boolean mostrar = !texto.isEmpty() || ciudadSeleccionada != null;
        ivLimpiarBusqueda.setVisibility(mostrar ? View.VISIBLE : View.GONE);
    }

    private void ocultarTeclado() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etBuscar.getWindowToken(), 0);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (!consultaPendiente && !todosLosHoteles.isEmpty()) {
            aplicarFiltros();
        }
    }

    @Override protected void onRestart() {
        super.onRestart();
        consultarDisponibilidad();
    }

    @Override protected void onDestroy() {
        consultaVersion++;
        super.onDestroy();
    }

    private void consultarDisponibilidad() {
        if (!com.example.proyecto_iotelito.data.ConexionCliente.disponible(this)) {
            mostrarSinConexion();
            return;
        }
        final int version = ++consultaVersion;
        List<Hotel> candidatos = new ArrayList<>();
        for (Hotel hotel : catalogoActual) if (hotel.active) candidatos.add(hotel);
        if (bookingSelection == null) {
            recibirHoteles(candidatos);
            return;
        }
        consultaPendiente = true;
        todosLosHoteles.clear();
        hotelAdapter.submitList(Collections.emptyList());
        btnFiltros.setEnabled(false);
        estadoBusqueda.setVisibility(View.VISIBLE);
        estadoBusqueda.setText(R.string.consultando_disponibilidad);
        estadoBusqueda.setOnClickListener(null);
        vacioView.setVisibility(View.GONE);
        tvConteo.setText(R.string.consultando_disponibilidad);
        com.example.proyecto_iotelito.data.ClientLocalTasks.runWithError(this, this,
                () -> com.example.proyecto_iotelito.data.ReservaRepository.getInstance(this)
                        .hotelesDisponibles(this, candidatos, bookingSelection.fechaEntrada(),
                                bookingSelection.fechaSalida(), bookingSelection.adultos, bookingSelection.ninos),
                hoteles -> { if (version == consultaVersion) recibirHoteles(hoteles); },
                error -> {
                    if (version != consultaVersion) return;
                    estadoBusqueda.setText(error instanceof IllegalArgumentException
                            ? error.getMessage() : getString(R.string.error_disponibilidad_reintentar));
                    estadoBusqueda.setOnClickListener(v -> consultarDisponibilidad());
                });
    }

    private void recibirHoteles(List<Hotel> hoteles) {
        if (!com.example.proyecto_iotelito.data.ConexionCliente.disponible(this)) {
            mostrarSinConexion();
            return;
        }
        consultaPendiente = false;
        boolean rangoCompleto = precioMinimo == dominioPrecioMin && precioMaximo == dominioPrecioMax;
        todosLosHoteles.clear();
        todosLosHoteles.addAll(hoteles);
        double[] dominio = calcularDominioPrecio();
        dominioPrecioMin = dominio[0];
        dominioPrecioMax = dominio[1];
        precioMinimo = rangoCompleto ? dominioPrecioMin : Math.max(dominioPrecioMin, Math.min(precioMinimo, dominioPrecioMax));
        precioMaximo = rangoCompleto ? dominioPrecioMax : Math.max(precioMinimo, Math.min(precioMaximo, dominioPrecioMax));
        btnFiltros.setEnabled(true);
        estadoBusqueda.setOnClickListener(null);
        estadoBusqueda.setVisibility(View.GONE);
        if (desplegableAbierto) {
            actualizarSugerenciasCiudades(etBuscar.getText().toString());
        }
        aplicarFiltros();
    }

    private void mostrarSinConexion() {
        consultaVersion++;
        consultaPendiente = true;
        btnFiltros.setEnabled(false);
        hotelAdapter.submitList(Collections.emptyList());
        estadoBusqueda.setText(R.string.cliente_sin_conexion);
        estadoBusqueda.setVisibility(View.VISIBLE);
        estadoBusqueda.setOnClickListener(null);
        vacioView.setVisibility(View.GONE);
        tvConteo.setText("Sin conexión");
    }

    private double[] calcularDominioPrecio() {
        if (todosLosHoteles.isEmpty()) return new double[]{0, 1000};
        double min = Double.MAX_VALUE;
        double max = 0;
        for (Hotel hotel : todosLosHoteles) {
            double precioDesde = precioDesde(hotel);
            min = Math.min(min, precioDesde);
            max = Math.max(max, precioDesde);
        }
        double desde = Math.max(0, Math.floor(min / 50.0) * 50 - 50);
        double hasta = Math.ceil(max / 50.0) * 50 + 50;
        if (hasta - desde < 50) {
            hasta = desde + 50;
        }
        return new double[]{desde, hasta};
    }

    /**
     * Panel de filtros como bottom sheet (Material Design): favoritos, calificación,
     * precio, servicios y orden. La ciudad se selecciona desde el buscador superior.
     */
    private void mostrarFiltros() {
        View sheetView = LayoutInflater.from(this).inflate(R.layout.sheet_filtros_hoteles, null);
        BottomSheetDialog dialog = new BottomSheetDialog(this);
        dialog.setContentView(sheetView);

        View scrollFiltros = sheetView.findViewById(R.id.scroll_filtros);
        int maxScrollPx = Math.min(Math.round(dpF(420)),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.52f));
        ConstraintLayout.LayoutParams scrollParams =
                (ConstraintLayout.LayoutParams) scrollFiltros.getLayoutParams();
        scrollParams.matchConstraintMaxHeight = maxScrollPx;
        scrollFiltros.setLayoutParams(scrollParams);

        View footerAcciones = sheetView.findViewById(R.id.footer_acciones);
        int baseBottomPadding = footerAcciones.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(footerAcciones, (v, insets) -> {
            Insets navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(),
                    baseBottomPadding + navBars.bottom);
            return insets;
        });

        dialog.setOnShowListener(dialogInterface -> {
            View panel = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (panel != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(panel);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });

        sheetView.findViewById(R.id.iv_cerrar_filtros).setOnClickListener(v -> dialog.dismiss());

        MaterialButton btnAplicar = sheetView.findViewById(R.id.btn_aplicar_sheet);

        boolean[] soloFavoritosTemp = {soloFavoritos};
        int[] calificacionTemp = {calificacionMinima};
        double[] precioTemp = {
                ajustarAPaso(precioMinimo, dominioPrecioMin, dominioPrecioMax),
                ajustarAPaso(precioMaximo, dominioPrecioMin, dominioPrecioMax)
        };
        if (precioTemp[0] > precioTemp[1]) {
            precioTemp[0] = dominioPrecioMin;
            precioTemp[1] = dominioPrecioMax;
        }
        Set<String> serviciosTemp = new LinkedHashSet<>(serviciosSeleccionados);
        int[] ordenTemp = {modoOrden};

        Runnable actualizarBotonAplicar = () -> {
            int cantidad = filtrarHoteles(
                    soloFavoritosTemp[0], ciudadSeleccionada, calificacionTemp[0],
                    precioTemp[0], precioTemp[1], serviciosTemp, ordenTemp[0]).size();
            btnAplicar.setText(getResources().getQuantityString(
                    R.plurals.btn_ver_hoteles_plural, cantidad, cantidad));
        };

        Chip chipFavSheet = sheetView.findViewById(R.id.chip_solo_favoritos_sheet);
        chipFavSheet.setChecked(soloFavoritosTemp[0]);
        actualizarIconoFavoritoChip(chipFavSheet, soloFavoritosTemp[0]);
        chipFavSheet.setOnCheckedChangeListener((boton, marcado) -> {
            soloFavoritosTemp[0] = marcado;
            actualizarIconoFavoritoChip(chipFavSheet, marcado);
            actualizarBotonAplicar.run();
        });

        ImageView[] estrellas = {
                sheetView.findViewById(R.id.iv_star_1),
                sheetView.findViewById(R.id.iv_star_2),
                sheetView.findViewById(R.id.iv_star_3),
                sheetView.findViewById(R.id.iv_star_4),
                sheetView.findViewById(R.id.iv_star_5),
        };
        TextView tvCalificacionValor = sheetView.findViewById(R.id.tv_calificacion_valor);
        Runnable actualizarEstrellas = () -> {
            for (int i = 0; i < estrellas.length; i++) {
                estrellas[i].setImageResource(i < calificacionTemp[0] ? R.drawable.ic_star : R.drawable.ic_star_border);
            }
            tvCalificacionValor.setText(calificacionTemp[0] == 0
                    ? getString(R.string.texto_calificacion_cualquiera)
                    : getString(R.string.texto_calificacion_minima, calificacionTemp[0]));
        };
        actualizarEstrellas.run();
        for (int i = 0; i < estrellas.length; i++) {
            int nuevaSeleccion = i + 1;
            estrellas[i].setOnClickListener(v -> {
                calificacionTemp[0] = calificacionTemp[0] == nuevaSeleccion ? 0 : nuevaSeleccion;
                actualizarEstrellas.run();
                actualizarBotonAplicar.run();
            });
        }

        RangeSlider slider = sheetView.findViewById(R.id.slider_precio);
        TextView tvPrecioValor = sheetView.findViewById(R.id.tv_precio_valor);
        slider.setValueFrom((float) dominioPrecioMin);
        slider.setValueTo((float) dominioPrecioMax);
        slider.setValues((float) precioTemp[0], (float) precioTemp[1]);
        tvPrecioValor.setText(getString(R.string.texto_rango_precio, precioTemp[0], precioTemp[1]));
        slider.addOnChangeListener((s, value, fromUser) -> {
            List<Float> valores = s.getValues();
            precioTemp[0] = valores.get(0);
            precioTemp[1] = valores.get(1);
            tvPrecioValor.setText(getString(R.string.texto_rango_precio, precioTemp[0], precioTemp[1]));
            actualizarBotonAplicar.run();
        });

        ChipGroup chipGroupServicios = sheetView.findViewById(R.id.chipgroup_servicios);
        Set<String> todosLosServicios = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (Hotel hotel : todosLosHoteles) {
            if (hotel.services == null) continue;
            for (String servicio : hotel.services) {
                if (servicio != null && !servicio.trim().isEmpty()) {
                    todosLosServicios.add(servicio.trim());
                }
            }
        }
        if (todosLosServicios.isEmpty()) {
            sheetView.findViewById(R.id.tv_label_servicios).setVisibility(View.GONE);
            chipGroupServicios.setVisibility(View.GONE);
            sheetView.findViewById(R.id.divider_servicios).setVisibility(View.GONE);
        } else {
            for (String servicio : todosLosServicios) {
                Chip chip = crearChipFiltro(servicio);
                chip.setChecked(serviciosSeleccionados.contains(servicio));
                chip.setChipIconResource(ServicioIconos.iconoPara(servicio));
                chip.setChipIconTint(ContextCompat.getColorStateList(this, R.color.io_teal));
                chip.setChipIconVisible(true);
                chip.setOnCheckedChangeListener((boton, marcado) -> {
                    if (marcado) {
                        serviciosTemp.add(servicio);
                    } else {
                        serviciosTemp.remove(servicio);
                    }
                    actualizarBotonAplicar.run();
                });
                chipGroupServicios.addView(chip);
            }
        }

        ChipGroup chipGroupOrden = sheetView.findViewById(R.id.chipgroup_orden);
        if (modoOrden == ORDEN_MENOR_A_MAYOR) {
            chipGroupOrden.check(R.id.chip_orden_menor_mayor);
        } else if (modoOrden == ORDEN_MAYOR_A_MENOR) {
            chipGroupOrden.check(R.id.chip_orden_mayor_menor);
        }
        chipGroupOrden.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                ordenTemp[0] = SIN_ORDEN;
            } else {
                ordenTemp[0] = checkedIds.get(0) == R.id.chip_orden_menor_mayor
                        ? ORDEN_MENOR_A_MAYOR : ORDEN_MAYOR_A_MENOR;
            }
            actualizarBotonAplicar.run();
        });

        sheetView.findViewById(R.id.btn_limpiar_sheet).setOnClickListener(v -> {
            soloFavoritosTemp[0] = false;
            chipFavSheet.setChecked(false);
            actualizarIconoFavoritoChip(chipFavSheet, false);

            calificacionTemp[0] = 0;
            actualizarEstrellas.run();

            precioTemp[0] = dominioPrecioMin;
            precioTemp[1] = dominioPrecioMax;
            slider.setValues((float) dominioPrecioMin, (float) dominioPrecioMax);
            tvPrecioValor.setText(getString(R.string.texto_rango_precio, dominioPrecioMin, dominioPrecioMax));

            serviciosTemp.clear();
            for (int i = 0; i < chipGroupServicios.getChildCount(); i++) {
                ((Chip) chipGroupServicios.getChildAt(i)).setChecked(false);
            }

            ordenTemp[0] = SIN_ORDEN;
            chipGroupOrden.clearCheck();
            actualizarBotonAplicar.run();
        });

        btnAplicar.setOnClickListener(v -> {
            soloFavoritos = soloFavoritosTemp[0];
            calificacionMinima = calificacionTemp[0];
            precioMinimo = precioTemp[0];
            precioMaximo = precioTemp[1];
            serviciosSeleccionados.clear();
            serviciosSeleccionados.addAll(serviciosTemp);
            modoOrden = ordenTemp[0];
            aplicarFiltros();
            dialog.dismiss();
        });

        actualizarBotonAplicar.run();
        dialog.show();
    }

    private Chip crearChipFiltro(String texto) {
        Chip chip = new Chip(this);
        chip.setId(View.generateViewId());
        chip.setText(texto);
        chip.setCheckable(true);
        chip.setTextSize(12);
        chip.setChipBackgroundColor(ContextCompat.getColorStateList(this, R.color.chip_bg_color));
        chip.setChipStrokeColor(ContextCompat.getColorStateList(this, R.color.chip_stroke_color));
        chip.setChipStrokeWidth(dpF(1));
        chip.setCheckedIconVisible(false);
        chip.setTextColor(ContextCompat.getColorStateList(this, R.color.chip_text_color));
        return chip;
    }

    private void actualizarIconoFavoritoChip(Chip chip, boolean marcado) {
        chip.setChipIconResource(marcado ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        int color = marcado
                ? Color.parseColor("#E53935")
                : ContextCompat.getColor(this, R.color.io_text_secondary);
        chip.setChipIconTint(ColorStateList.valueOf(color));
    }

    private void limpiarFiltros() {
        soloFavoritos = false;
        ciudadSeleccionada = null;
        ciudadMostrada = "";
        setTextoBuscador("");
        cerrarDesplegableCiudades(false);
        calificacionMinima = 0;
        precioMinimo = dominioPrecioMin;
        precioMaximo = dominioPrecioMax;
        serviciosSeleccionados.clear();
        modoOrden = SIN_ORDEN;
        aplicarFiltros();
    }

    private int contarFiltrosPanel() {
        int total = 0;
        if (soloFavoritos) total++;
        if (calificacionMinima > 0) total++;
        if (precioMinimo > dominioPrecioMin || precioMaximo < dominioPrecioMax) total++;
        if (!serviciosSeleccionados.isEmpty()) total++;
        if (modoOrden != SIN_ORDEN) total++;
        return total;
    }

    private List<Hotel> filtrarHoteles(boolean soloFavs, String ciudad, int minCalif, double minPrecio,
                                       double maxPrecio, Set<String> servicios, int orden) {
        String ciudadNorm = ciudad == null ? null : normalizar(ciudad);
        List<Hotel> resultado = new ArrayList<>();
        for (Hotel hotel : todosLosHoteles) {
            if (soloFavs && !FavoritosHoteles.esFavorito(this, hotel.id)) {
                continue;
            }
            if (ciudadNorm != null && !ciudadNorm.equals(normalizar(hotel.city))) {
                continue;
            }
            if (hotel.rating < minCalif) {
                continue;
            }
            double precioDesde = precioDesde(hotel);
            if (precioDesde < minPrecio || precioDesde > maxPrecio) {
                continue;
            }
            if (!servicios.isEmpty() && !contieneTodosLosServicios(hotel.services, servicios)) {
                continue;
            }
            resultado.add(hotel);
        }

        if (orden == ORDEN_MENOR_A_MAYOR) {
            Collections.sort(resultado, Comparator.comparingDouble(this::precioDesde));
        } else if (orden == ORDEN_MAYOR_A_MENOR) {
            Collections.sort(resultado, (a, b) -> Double.compare(precioDesde(b), precioDesde(a)));
        }
        return resultado;
    }

    private boolean contieneTodosLosServicios(String[] hotelServices, Set<String> requeridos) {
        if (hotelServices == null || hotelServices.length == 0) return false;
        Set<String> disponibles = new LinkedHashSet<>();
        for (String s : hotelServices) {
            if (s != null) disponibles.add(normalizar(s));
        }
        for (String req : requeridos) {
            if (!disponibles.contains(normalizar(req))) return false;
        }
        return true;
    }

    private void aplicarFiltros() {
        if (consultaPendiente) return;
        List<Hotel> resultado = filtrarHoteles(
                soloFavoritos, ciudadSeleccionada, calificacionMinima, precioMinimo, precioMaximo,
                serviciosSeleccionados, modoOrden);

        int filtrosPanel = contarFiltrosPanel();
        btnFiltros.setText(filtrosPanel > 0
                ? getString(R.string.btn_filtros_activos, filtrosPanel)
                : getString(R.string.btn_filtros));
        tvLimpiarFiltros.setVisibility(
                filtrosPanel > 0 || ciudadSeleccionada != null ? View.VISIBLE : View.GONE);
        tvConteo.setText(getResources().getQuantityString(
                R.plurals.hoteles_encontrados_plural, resultado.size(), resultado.size()));

        renderHoteles(resultado);
    }

    private void renderHoteles(List<Hotel> hoteles) {
        if (hoteles.isEmpty()) {
            boolean soloSinFavoritos = soloFavoritos && contarFiltrosPanel() == 1 && ciudadSeleccionada == null;
            vacioView.setText(soloSinFavoritos ? R.string.sin_hoteles_favoritos : R.string.sin_resultados_hoteles);
            vacioView.setVisibility(View.VISIBLE);
        } else {
            vacioView.setVisibility(View.GONE);
        }
        hotelAdapter.submitList(hoteles);
        if (!hoteles.isEmpty()) {
            rvHoteles.scrollToPosition(0);
        }
    }

    private double ajustarAPaso(double valor, double min, double max) {
        double clamped = Math.max(min, Math.min(valor, max));
        double snapped = min + Math.round((clamped - min) / 10.0) * 10.0;
        return Math.max(min, Math.min(snapped, max));
    }

    private String normalizar(String texto) {
        if (texto == null) return "";
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinTildes.trim().toLowerCase(Locale.ROOT);
    }

    private double precioDesde(Hotel hotel) {
        return com.example.proyecto_iotelito.data.InventarioCliente.precioDesde(hotel);
    }

    private float dpF(int value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private static final class CiudadSugeridaAdapter
            extends RecyclerView.Adapter<CiudadSugeridaAdapter.ViewHolder> {

        interface OnCiudadClick {
            void onSelect(CatalogoDestinos.DestinoOpcion opcion);
        }

        private final List<CatalogoDestinos.DestinoOpcion> items;
        private final OnCiudadClick listener;

        CiudadSugeridaAdapter(List<CatalogoDestinos.DestinoOpcion> items, OnCiudadClick listener) {
            this.items = items;
            this.listener = listener;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View row = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_destino_sugerido, parent, false);
            return new ViewHolder(row);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            CatalogoDestinos.DestinoOpcion item = items.get(position);
            holder.titulo.setText(item.titulo);
            holder.subtitulo.setText(item.subtitulo);
            holder.icono.setImageResource(R.drawable.ic_location_pin);
            holder.itemView.setOnClickListener(v -> listener.onSelect(item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class ViewHolder extends RecyclerView.ViewHolder {
            final ImageView icono;
            final TextView titulo;
            final TextView subtitulo;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                icono = itemView.findViewById(R.id.iv_icono_destino);
                titulo = itemView.findViewById(R.id.tv_titulo_destino);
                subtitulo = itemView.findViewById(R.id.tv_subtitulo_destino);
            }
        }
    }
}
