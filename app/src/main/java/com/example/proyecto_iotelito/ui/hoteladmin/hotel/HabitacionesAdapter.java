package com.example.proyecto_iotelito.ui.hoteladmin.hotel;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.hoteladmin.OcupacionHabitaciones;
import com.example.proyecto_iotelito.databinding.ItemHoteladminHabitacionBinding;
import com.example.proyecto_iotelito.databinding.ItemHoteladminHabitacionSeccionBinding;
import com.example.proyecto_iotelito.model.hoteladmin.Habitacion;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Habitaciones agrupadas por tipo en secciones desplegables. Cada sección dice cuántas
 * hay y, en verde, cuántas tienen un huésped hoy; al tocarla se muestran u ocultan sus
 * tarjetas. Cada tarjeta muestra su código y su estado: Ocupada, Checkout pendiente,
 * Libre o Deshabilitada (los mismos colores que la pestaña Reservas).
 */
public class HabitacionesAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public interface OnHabitacionActionListener {
        void onEditar(Habitacion habitacion);
        void onEliminar(Habitacion habitacion);
    }

    private static final int TIPO_SECCION = 0;
    private static final int TIPO_HABITACION = 1;
    /** Cambio parcial de una cabecera: solo gira la flecha, sin redibujar la tarjeta. */
    private static final Object PAYLOAD_DESPLIEGUE = new Object();

    /** Cabecera de un grupo de habitaciones del mismo tipo. */
    private static final class Seccion {
        final String tipo; final List<Habitacion> habitaciones; final int conHuesped;
        Seccion(String tipo, List<Habitacion> habitaciones, int conHuesped) {
            this.tipo = tipo; this.habitaciones = habitaciones; this.conHuesped = conHuesped;
        }
        String clave() { return tipo.toLowerCase(Locale.ROOT); }
    }

    private final List<Seccion> secciones = new ArrayList<>();
    /** Lo que se dibuja: cada Seccion seguida de sus habitaciones si está abierta. */
    private final List<Object> items = new ArrayList<>();
    /** Tipos abiertos (en minúsculas). Se conservan al actualizar los datos. */
    private final Set<String> abiertas = new HashSet<>();
    /** Ocupación de hoy por ID de habitación; null mientras no se conocen las reservas. */
    @Nullable private Map<Integer, OcupacionHabitaciones.Estado> ocupacion;
    private final OnHabitacionActionListener listener;

    public HabitacionesAdapter(OnHabitacionActionListener listener) {
        this.listener = listener;
    }

    public void setHabitaciones(List<Habitacion> nuevas, @Nullable Map<Integer, OcupacionHabitaciones.Estado> ocupacionHoy) {
        ocupacion = ocupacionHoy;
        secciones.clear();
        for (Map.Entry<String, List<Habitacion>> grupo : OcupacionHabitaciones.porTipo(nuevas).entrySet()) {
            int conHuesped = 0;
            if (ocupacion != null) for (Habitacion habitacion : grupo.getValue()) if (ocupacion.containsKey(habitacion.id)) conHuesped++;
            secciones.add(new Seccion(grupo.getKey(), grupo.getValue(), conHuesped));
        }
        items.clear();
        for (Seccion seccion : secciones) {
            items.add(seccion);
            if (abiertas.contains(seccion.clave())) items.addAll(seccion.habitaciones);
        }
        notifyDataSetChanged();
    }

    /** Tipos abiertos, para guardarlos al rotar la pantalla. */
    public ArrayList<String> getSeccionesAbiertas() {
        return new ArrayList<>(abiertas);
    }

    /** Restaura los tipos abiertos; se aplica en el siguiente {@link #setHabitaciones}. */
    public void setSeccionesAbiertas(@Nullable Collection<String> claves) {
        abiertas.clear();
        if (claves != null) abiertas.addAll(claves);
    }

    private void alternar(int posicion) {
        if (posicion == RecyclerView.NO_POSITION || !(items.get(posicion) instanceof Seccion)) return;
        Seccion seccion = (Seccion) items.get(posicion);
        int cantidad = seccion.habitaciones.size();
        if (abiertas.remove(seccion.clave())) {
            items.subList(posicion + 1, posicion + 1 + cantidad).clear();
            notifyItemRangeRemoved(posicion + 1, cantidad);
        } else {
            abiertas.add(seccion.clave());
            items.addAll(posicion + 1, seccion.habitaciones);
            notifyItemRangeInserted(posicion + 1, cantidad);
        }
        notifyItemChanged(posicion, PAYLOAD_DESPLIEGUE);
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
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, @NonNull List<Object> payloads) {
        if (holder instanceof SeccionViewHolder && payloads.contains(PAYLOAD_DESPLIEGUE)) {
            ((SeccionViewHolder) holder).mostrarDespliegue((Seccion) items.get(position), true);
            return;
        }
        onBindViewHolder(holder, position);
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

    class SeccionViewHolder extends RecyclerView.ViewHolder {
        private final ItemHoteladminHabitacionSeccionBinding binding;

        SeccionViewHolder(ItemHoteladminHabitacionSeccionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            binding.cardSeccion.setOnClickListener(v -> alternar(getBindingAdapterPosition()));
        }

        void bind(Seccion seccion) {
            Context context = itemView.getContext();
            binding.tvSeccionTipo.setText(seccion.tipo);
            binding.tvSeccionResumen.setText(context.getResources().getQuantityString(
                    R.plurals.hoteladmin_seccion_habitaciones, seccion.habitaciones.size(), seccion.habitaciones.size()));
            boolean conHuesped = seccion.conHuesped > 0;
            binding.tvSeccionOcupadas.setVisibility(conHuesped ? View.VISIBLE : View.GONE);
            if (conHuesped) {
                binding.tvSeccionOcupadas.setText(context.getResources().getQuantityString(
                        R.plurals.hoteladmin_ocupadas_hoy, seccion.conHuesped, seccion.conHuesped));
            }
            mostrarDespliegue(seccion, false);
        }

        /** Flecha hacia abajo cerrada y hacia arriba abierta; TalkBack anuncia el estado. */
        void mostrarDespliegue(Seccion seccion, boolean animar) {
            boolean abierta = abiertas.contains(seccion.clave());
            float rotacion = abierta ? 180f : 0f;
            binding.ivSeccionFlecha.animate().cancel();
            if (animar) binding.ivSeccionFlecha.animate().rotation(rotacion).setDuration(200).start();
            else binding.ivSeccionFlecha.setRotation(rotacion);

            Context context = itemView.getContext();
            // Abierta: fondo y borde verde azulado para distinguirla de las tarjetas que agrupa.
            binding.cardSeccion.setCardBackgroundColor(ContextCompat.getColor(context,
                    abierta ? R.color.io_info_bg : R.color.io_surface));
            binding.cardSeccion.setStrokeColor(ContextCompat.getColor(context,
                    abierta ? R.color.io_teal : R.color.io_divider));
            ViewCompat.setStateDescription(binding.cardSeccion, context.getString(
                    abierta ? R.string.hoteladmin_seccion_expandida : R.string.hoteladmin_seccion_contraida));
            ViewCompat.replaceAccessibilityAction(binding.cardSeccion,
                    AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK,
                    context.getString(abierta ? R.string.hoteladmin_seccion_ocultar : R.string.hoteladmin_seccion_mostrar),
                    null);
        }
    }

    class HabitacionViewHolder extends RecyclerView.ViewHolder {
        private final ItemHoteladminHabitacionBinding binding;

        HabitacionViewHolder(ItemHoteladminHabitacionBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
            // Sangría para que se lea que la tarjeta pertenece a la sección de arriba.
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) binding.getRoot().getLayoutParams();
            params.setMarginStart(Math.round(12 * binding.getRoot().getResources().getDisplayMetrics().density));
            binding.getRoot().setLayoutParams(params);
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
