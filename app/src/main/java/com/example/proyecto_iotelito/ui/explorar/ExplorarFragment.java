package com.example.proyecto_iotelito.ui.explorar;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.PerfilRepository;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.ui.booking.DetalleHotelActivity;
import com.example.proyecto_iotelito.ui.booking.ResultadosActivity;
import com.example.proyecto_iotelito.ui.hoteles.HotelAdapter;
import com.example.proyecto_iotelito.ui.hoteles.ListaHotelesActivity;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.CompositeDateValidator;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Pestaña "Explorar": panel de búsqueda + hoteles recomendados.
 * Punto de entrada del flujo Explorar -> Resultados -> Detalle -> Reserva.
 */
public class ExplorarFragment extends Fragment {

    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");
    private static final Locale LOCALE_PE = new Locale.Builder().setLanguage("es").setRegion("PE").build();
    private static final long ONE_DAY_MS = 24L * 60 * 60 * 1000;

    private static final int MIN_ADULTOS = 1;
    private static final int MAX_ADULTOS = 10;
    private static final int MIN_NINOS = 0;
    private static final int MAX_NINOS = 10;

    private TextView tvDestino;
    private String destinoSeleccionado = "";
    private final List<Hotel> hotelesActivos = new ArrayList<>();
    private TextView tvFechaEntrada;
    private TextView tvFechaSalida;
    private TextView tvHuespedes;

    private long fechaEntradaMillis;
    private long fechaSalidaMillis;
    private int adultos = 2;
    private int ninos = 1;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                              @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_explorar, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        actualizarSaludo(view);

        tvDestino = view.findViewById(R.id.tv_destino);
        actualizarTextoDestino();
        view.findViewById(R.id.row_destino).setOnClickListener(v -> mostrarSelectorDestino());

        inicializarFechasPorDefecto();
        tvFechaEntrada = view.findViewById(R.id.tv_fecha_entrada);
        tvFechaSalida = view.findViewById(R.id.tv_fecha_salida);
        actualizarTextosFecha();

        view.findViewById(R.id.row_fecha_entrada).setOnClickListener(v -> mostrarSelectorFecha(true));
        view.findViewById(R.id.row_fecha_salida).setOnClickListener(v -> mostrarSelectorFecha(false));

        tvHuespedes = view.findViewById(R.id.tv_huespedes);
        actualizarTextoHuespedes();
        view.findViewById(R.id.row_huespedes).setOnClickListener(v -> mostrarSelectorHuespedes());

        MaterialButton btnBuscar = view.findViewById(R.id.btn_buscar_hoteles);
        btnBuscar.setOnClickListener(v -> abrirResultados());

        RecyclerView rvRecomendados = view.findViewById(R.id.rv_hoteles_recomendados);
        rvRecomendados.setLayoutManager(new LinearLayoutManager(
                requireContext(), LinearLayoutManager.HORIZONTAL, false));
        rvRecomendados.setNestedScrollingEnabled(false);
        HotelAdapter recomendadosAdapter = new HotelAdapter(
                HotelAdapter.TipoTarjeta.HORIZONTAL, hotel -> {
                    Intent intent = new Intent(getActivity(), DetalleHotelActivity.class);
                    intent.putExtra(DetalleHotelActivity.EXTRA_HOTEL_ID, hotel.id);
                    startActivity(intent);
                });
        rvRecomendados.setAdapter(recomendadosAdapter);
        if (hotelesActivos.isEmpty()) {
            com.example.proyecto_iotelito.ui.common.LoadingOverlay.mostrar(getActivity(), "Cargando hoteles…");
        }
        com.example.proyecto_iotelito.data.HotelCatalogRepository.observar(requireContext())
                .observe(getViewLifecycleOwner(), hoteles -> {
                    com.example.proyecto_iotelito.ui.common.LoadingOverlay.ocultar(getActivity());
                    List<Hotel> activos = new ArrayList<>();
                    for (Hotel hotel : hoteles) if (hotel.active) activos.add(hotel);
                    hotelesActivos.clear();
                    hotelesActivos.addAll(activos);
                    recomendadosAdapter.submitList(activos);
                });

        view.findViewById(R.id.tv_ver_todos).setOnClickListener(v -> {
            Intent intent = new Intent(getActivity(), ListaHotelesActivity.class);
            startActivity(intent);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (getView() != null) actualizarSaludo(getView());
    }

    private void actualizarSaludo(View view) {
        TextView tvSaludo = view.findViewById(R.id.tv_saludo);
        tvSaludo.setText(getString(R.string.saludo,
                PerfilRepository.cargar(requireContext()).firstName()));
    }

    private void inicializarFechasPorDefecto() {
        // "Hoy" según Lima (no UTC: desde las 19:00 la fecha UTC ya es mañana). El calendario
        // de Material trabaja con la medianoche UTC de cada día, por eso se convierte así.
        java.time.LocalDate hoy = java.time.LocalDate.now(java.time.ZoneId.of("America/Lima"));
        fechaEntradaMillis = hoy.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
        fechaSalidaMillis = hoy.plusDays(3).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
    }

    /**
     * Mantiene al menos una noche. La política compartida habilita temporalmente fechas pasadas.
     */
    private void mostrarSelectorFecha(boolean esEntrada) {
        List<CalendarConstraints.DateValidator> validadores = new ArrayList<>();
        validadores.add(DateValidatorPointForward.from(com.example.proyecto_iotelito.data.BookingDatePolicy.inicioCalendarioMillis()));
        if (!esEntrada) {
            validadores.add(DateValidatorPointForward.from(fechaEntradaMillis + ONE_DAY_MS));
        }

        long seleccionInicial = esEntrada
                ? fechaEntradaMillis
                : Math.max(fechaSalidaMillis, fechaEntradaMillis + ONE_DAY_MS);

        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setValidator(CompositeDateValidator.allOf(validadores))
                .setOpenAt(seleccionInicial)
                .build();

        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(esEntrada ? R.string.titulo_selector_fecha_entrada : R.string.titulo_selector_fecha_salida)
                .setSelection(seleccionInicial)
                .setCalendarConstraints(constraints)
                .build();

        picker.addOnPositiveButtonClickListener(seleccionMillis -> {
            if (esEntrada) {
                fechaEntradaMillis = seleccionMillis;
                if (fechaEntradaMillis >= fechaSalidaMillis) {
                    fechaSalidaMillis = fechaEntradaMillis + ONE_DAY_MS;
                }
            } else {
                fechaSalidaMillis = seleccionMillis;
            }
            actualizarTextosFecha();
        });

        picker.show(getParentFragmentManager(), "date_picker");
    }

    private void actualizarTextosFecha() {
        SimpleDateFormat formato = new SimpleDateFormat("d MMM", LOCALE_PE);
        formato.setTimeZone(UTC);
        tvFechaEntrada.setText(formato.format(fechaEntradaMillis));
        tvFechaSalida.setText(formato.format(fechaSalidaMillis));
    }

    private String formatearRangoFechas() {
        SimpleDateFormat formato = new SimpleDateFormat("d MMM", LOCALE_PE);
        formato.setTimeZone(UTC);
        return formato.format(fechaEntradaMillis) + " – " + formato.format(fechaSalidaMillis);
    }

    /**
     * Diálogo con steppers de Adultos/Niños (Clase 3.2 - Dialogs). Los cambios
     * se aplican sobre copias locales y solo se confirman al pulsar "Aplicar".
     */
    private void mostrarSelectorHuespedes() {
        View dialogView = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_huespedes, null);

        TextView tvAdultos = dialogView.findViewById(R.id.tv_adultos);
        TextView tvNinos = dialogView.findViewById(R.id.tv_ninos);
        ImageView btnMenosAdultos = dialogView.findViewById(R.id.btn_menos_adultos);
        ImageView btnMasAdultos = dialogView.findViewById(R.id.btn_mas_adultos);
        ImageView btnMenosNinos = dialogView.findViewById(R.id.btn_menos_ninos);
        ImageView btnMasNinos = dialogView.findViewById(R.id.btn_mas_ninos);

        int[] adultosTemp = {adultos};
        int[] ninosTemp = {ninos};

        Runnable actualizarVista = () -> {
            tvAdultos.setText(String.valueOf(adultosTemp[0]));
            tvNinos.setText(String.valueOf(ninosTemp[0]));
            actualizarEstadoStepper(btnMenosAdultos, adultosTemp[0] > MIN_ADULTOS);
            actualizarEstadoStepper(btnMasAdultos, adultosTemp[0] < MAX_ADULTOS);
            actualizarEstadoStepper(btnMenosNinos, ninosTemp[0] > MIN_NINOS);
            actualizarEstadoStepper(btnMasNinos, ninosTemp[0] < MAX_NINOS);
        };
        actualizarVista.run();

        btnMenosAdultos.setOnClickListener(v -> {
            if (adultosTemp[0] > MIN_ADULTOS) {
                adultosTemp[0]--;
                actualizarVista.run();
            }
        });
        btnMasAdultos.setOnClickListener(v -> {
            if (adultosTemp[0] < MAX_ADULTOS) {
                adultosTemp[0]++;
                actualizarVista.run();
            }
        });
        btnMenosNinos.setOnClickListener(v -> {
            if (ninosTemp[0] > MIN_NINOS) {
                ninosTemp[0]--;
                actualizarVista.run();
            }
        });
        btnMasNinos.setOnClickListener(v -> {
            if (ninosTemp[0] < MAX_NINOS) {
                ninosTemp[0]++;
                actualizarVista.run();
            }
        });

        new MaterialAlertDialogBuilder(requireContext())
                .setView(dialogView)
                .setPositiveButton(R.string.btn_aplicar, (dialog, which) -> {
                    adultos = adultosTemp[0];
                    ninos = ninosTemp[0];
                    actualizarTextoHuespedes();
                })
                .setNegativeButton(R.string.btn_cancelar, null)
                .show();
    }

    private void actualizarEstadoStepper(ImageView boton, boolean habilitado) {
        boton.setEnabled(habilitado);
        boton.setAlpha(habilitado ? 1f : 0.35f);
    }

    private void actualizarTextoHuespedes() {
        tvHuespedes.setText(formatearHuespedes());
    }

    private String formatearHuespedes() {
        String textoAdultos = getResources().getQuantityString(R.plurals.adultos_plural, adultos, adultos);
        if (ninos <= 0) {
            return textoAdultos;
        }
        String textoNinos = getResources().getQuantityString(R.plurals.ninos_plural, ninos, ninos);
        return textoAdultos + ", " + textoNinos;
    }

    private void actualizarTextoDestino() {
        if (TextUtils.isEmpty(destinoSeleccionado)) {
            tvDestino.setText(R.string.hint_destino);
            tvDestino.setTextColor(ContextCompat.getColor(requireContext(), R.color.io_text_muted));
        } else {
            tvDestino.setText(destinoSeleccionado);
            tvDestino.setTextColor(ContextCompat.getColor(requireContext(), R.color.io_text_primary));
        }
    }

    private void mostrarSelectorDestino() {
        View sheetView = LayoutInflater.from(requireContext())
                .inflate(R.layout.sheet_seleccionar_destino, null);
        BottomSheetDialog dialog = new BottomSheetDialog(requireContext());
        dialog.setContentView(sheetView);

        RecyclerView rvDestinos = sheetView.findViewById(R.id.rv_destinos);
        int maxListPx = Math.min(
                Math.round(380 * getResources().getDisplayMetrics().density),
                Math.round(getResources().getDisplayMetrics().heightPixels * 0.48f));
        ConstraintLayout.LayoutParams rvParams =
                (ConstraintLayout.LayoutParams) rvDestinos.getLayoutParams();
        rvParams.matchConstraintMaxHeight = maxListPx;
        rvDestinos.setLayoutParams(rvParams);

        int baseBottomPadding = rvDestinos.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(rvDestinos, (v, insets) -> {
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

        sheetView.findViewById(R.id.iv_cerrar_destino).setOnClickListener(v -> dialog.dismiss());

        EditText etBuscarDestino = sheetView.findViewById(R.id.et_buscar_destino);
        ImageView ivLimpiarBusqueda = sheetView.findViewById(R.id.iv_limpiar_busqueda_destino);
        TextView tvSeccion = sheetView.findViewById(R.id.tv_seccion_destinos);
        TextView tvSinDestinos = sheetView.findViewById(R.id.tv_sin_destinos);

        List<CatalogoDestinos.DestinoOpcion> todasOpciones =
                CatalogoDestinos.construirOpciones(hotelesActivos);
        List<CatalogoDestinos.DestinoOpcion> visibles = new ArrayList<>();

        DestinoSugeridoAdapter adapter = new DestinoSugeridoAdapter(visibles, opcion -> {
            destinoSeleccionado = opcion.valorSeleccionado;
            actualizarTextoDestino();
            dialog.dismiss();
        });
        rvDestinos.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvDestinos.setAdapter(adapter);

        Runnable aplicarFiltro = () -> {
            String query = etBuscarDestino.getText().toString();
            ivLimpiarBusqueda.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
            tvSeccion.setText(query.trim().isEmpty()
                    ? R.string.seccion_destinos_populares
                    : R.string.seccion_destinos_coincidencias);
            visibles.clear();
            visibles.addAll(CatalogoDestinos.filtrar(todasOpciones, query));
            adapter.notifyDataSetChanged();
            boolean vacio = visibles.isEmpty();
            rvDestinos.setVisibility(vacio ? View.GONE : View.VISIBLE);
            tvSinDestinos.setVisibility(vacio ? View.VISIBLE : View.GONE);
        };

        ivLimpiarBusqueda.setOnClickListener(v -> etBuscarDestino.setText(""));
        etBuscarDestino.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                aplicarFiltro.run();
            }

            @Override
            public void afterTextChanged(Editable s) { }
        });
        etBuscarDestino.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH && !visibles.isEmpty()) {
                destinoSeleccionado = visibles.get(0).valorSeleccionado;
                actualizarTextoDestino();
                dialog.dismiss();
                return true;
            }
            return false;
        });

        aplicarFiltro.run();
        dialog.show();
    }

    private void abrirResultados() {
        String destino = destinoSeleccionado == null ? "" : destinoSeleccionado.trim();
        if (TextUtils.isEmpty(destino)) {
            Toast.makeText(requireContext(), R.string.toast_selecciona_destino, Toast.LENGTH_SHORT).show();
            mostrarSelectorDestino();
            return;
        }
        int totalHuespedes = adultos + ninos;
        String resumen = formatearRangoFechas() + " · "
                + getResources().getQuantityString(R.plurals.huespedes_total_plural, totalHuespedes, totalHuespedes);

        Intent intent = new Intent(getActivity(), ResultadosActivity.class);
        intent.putExtra(ResultadosActivity.EXTRA_DESTINO, destino);
        intent.putExtra(ResultadosActivity.EXTRA_RESUMEN, resumen);
        seleccionActual().putInto(intent);
        startActivity(intent);
    }

    private com.example.proyecto_iotelito.ui.booking.BookingSelection seleccionActual() {
        return new com.example.proyecto_iotelito.ui.booking.BookingSelection(
                fechaEntradaMillis, fechaSalidaMillis, adultos, ninos);
    }

    private static final class DestinoSugeridoAdapter
            extends RecyclerView.Adapter<DestinoSugeridoAdapter.ViewHolder> {

        interface OnDestinoClick {
            void onSelect(CatalogoDestinos.DestinoOpcion opcion);
        }

        private final List<CatalogoDestinos.DestinoOpcion> items;
        private final OnDestinoClick listener;

        DestinoSugeridoAdapter(List<CatalogoDestinos.DestinoOpcion> items, OnDestinoClick listener) {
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
