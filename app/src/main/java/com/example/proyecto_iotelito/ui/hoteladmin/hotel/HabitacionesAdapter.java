package com.example.proyecto_iotelito.ui.hoteladmin.hotel;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.hoteladmin.OcupacionHabitaciones;
import com.example.proyecto_iotelito.databinding.ItemHoteladminHabitacionBinding;
import com.example.proyecto_iotelito.databinding.ItemHoteladminHabitacionSeccionBinding;
import com.example.proyecto_iotelito.model.hoteladmin.Habitacion;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Habitaciones agrupadas por tipo. Cada sección dice cuántas hay y cuántas tienen un
 * huésped hoy; cada tarjeta muestra su código y su estado: Ocupada, Checkout pendiente,
 * Libre o Deshabilitada (los mismos colores que la pestaña Reservas).
 */
public class HabitacionesAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnHabitacionActionListener {
        void onEditar(Habitacion habitacion);
        void onEliminar(Habitacion habitacion);
    }

    private static final int TIPO_SECCION = 0;
    private static final int TIPO_HABITACION = 1;

    /** Cabecera de un grupo de habitaciones del mismo tipo. */
    private static final class Seccion {
        final String tipo; final int total; final int conHuesped;
        Seccion(String tipo, int total, int conHuesped) { this.tipo = tipo; this.total = total; this.conHuesped = conHuesped; }
    }

    private final List<Object> items = new ArrayList<>();
    /** Ocupación de hoy por ID de habitación; null mientras no se conocen las reservas. */
    @Nullable private Map<Integer, OcupacionHabitaciones.Estado> ocupacion;
    private final OnHabitacionActionListener listener;

    public HabitacionesAdapter(OnHabitacionActionListener listener) {
        this.listener = listener;
    }

    public void setHabitaciones(List<Habitacion> nuevas, @Nullable Map<Integer, OcupacionHabitaciones.Estado> ocupacionHoy) {
        ocupacion = ocupacionHoy;
        items.clear();
        for (Map.Entry<String, List<Habitacion>> grupo : OcupacionHabitaciones.porTipo(nuevas).entrySet()) {
            int conHuesped = 0;
            if (ocupacion != null) for (Habitacion habitacion : grupo.getValue()) if (ocupacion.containsKey(habitacion.id)) conHuesped++;
            items.add(new Seccion(grupo.getKey(), grupo.getValue().size(), conHuesped));
            items.addAll(grupo.getValue());
        }
        notifyDataSetChanged();
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position) instanceof Seccion ? TIPO_SECCION : TIPO_HABITACION;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == TIPO_SECCION) {
            return new SeccionViewHolder(ItemHoteladminHabitacionSeccionBinding.inflate(inflater, parent, false));
        }
        return new HabitacionViewHolder(ItemHoteladminHabitacionBinding.inflate(inflater, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        Object item = items.get(position);
        if (holder instanceof SeccionViewHolder) ((SeccionViewHolder) holder).bind((Seccion) item);
        else ((HabitacionViewHolder) holder).bind((Habitacion) item);
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class SeccionViewHolder extends RecyclerView.ViewHolder {
        private final ItemHoteladminHabitacionSeccionBinding binding;

        SeccionViewHolder(ItemHoteladminHabitacionSeccionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Seccion seccion) {
            Context context = itemView.getContext();
            binding.tvSeccionTipo.setText(seccion.tipo);
            String resumen = context.getResources().getQuantityString(
                    R.plurals.hoteladmin_seccion_habitaciones, seccion.total, seccion.total);
            if (seccion.conHuesped > 0) {
                resumen += " · " + context.getResources().getQuantityString(
                        R.plurals.hoteladmin_ocupadas_hoy, seccion.conHuesped, seccion.conHuesped);
            }
            binding.tvSeccionResumen.setText(resumen);
        }
    }

    class HabitacionViewHolder extends RecyclerView.ViewHolder {
        private final ItemHoteladminHabitacionBinding binding;

        HabitacionViewHolder(ItemHoteladminHabitacionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(Habitacion habitacion) {
            Context context = itemView.getContext();
            binding.ivFoto.setImageResource(habitacion.fotoRes);
            binding.tvTipo.setText(OcupacionHabitaciones.titulo(habitacion));
            binding.tvAforoArea.setText(context.getString(
                    R.string.hoteladmin_aforo_area, habitacion.aforo(), habitacion.areaM2));
            binding.tvPrecio.setText(context.getString(R.string.hoteladmin_moneda,
                    String.format(Locale.US, "%,.0f", habitacion.precioNoche)));
            mostrarEstado(context, OcupacionHabitaciones.estado(habitacion, ocupacion));
            binding.tvEditar.setOnClickListener(v -> listener.onEditar(habitacion));
            binding.tvEliminar.setOnClickListener(v -> listener.onEliminar(habitacion));
        }

        private void mostrarEstado(Context context, OcupacionHabitaciones.Estado estado) {
            int texto, fondo, color;
            switch (estado) {
                case OCUPADA:
                    texto = R.string.hoteladmin_badge_ocupada;
                    fondo = R.color.io_success_bg; color = R.color.io_success_text;
                    break;
                case EN_CHECKOUT:
                    texto = R.string.hoteladmin_estado_checkout;
                    fondo = R.color.io_warning_bg; color = R.color.io_warning_text;
                    break;
                case DESHABILITADA:
                    texto = R.string.hoteladmin_badge_deshabilitada;
                    fondo = R.color.io_danger_bg; color = R.color.io_danger_text;
                    break;
                case LIBRE:
                    texto = R.string.hoteladmin_badge_libre;
                    fondo = R.color.io_divider; color = R.color.io_text_secondary;
                    break;
                default:
                    // Sin datos de reservas todavía: no se muestra nada antes que un estado falso.
                    binding.tvBadge.setVisibility(View.GONE);
                    return;
            }
            binding.tvBadge.setVisibility(View.VISIBLE);
            binding.tvBadge.setText(texto);
            binding.tvBadge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(context, fondo)));
            binding.tvBadge.setTextColor(ContextCompat.getColor(context, color));
        }
    }
}
