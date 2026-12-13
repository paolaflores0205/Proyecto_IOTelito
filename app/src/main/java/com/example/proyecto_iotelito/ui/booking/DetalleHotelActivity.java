package com.example.proyecto_iotelito.ui.booking;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.ClientLocalTasks;
import com.example.proyecto_iotelito.data.HotelCatalogRepository;
import com.example.proyecto_iotelito.data.HotelImageLoader;
import com.example.proyecto_iotelito.data.HotelMedia;
import com.example.proyecto_iotelito.data.SampleData;
import com.example.proyecto_iotelito.model.Attraction;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.model.hoteladmin.Servicio;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.Locale;

/**
 * Detalle de un hotel: galería, descripción, servicios (Chips) y
 * atracciones cercanas. Navega a las opciones que cubren al grupo seleccionado.
 */
public class DetalleHotelActivity extends AppCompatActivity {

    public static final String EXTRA_HOTEL_ID = "extra_hotel_id";

    private static final int[] SERVICE_ICONS = {
            R.drawable.ic_wifi, R.drawable.ic_local_cafe, R.drawable.ic_cancel
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detalle_hotel);

        int hotelId = getIntent().getIntExtra(EXTRA_HOTEL_ID, 1);
        com.example.proyecto_iotelito.data.ClientDataLoader.hotel(this, hotelId, hotel -> {
        boolean desdeBusqueda = BookingSelection.isPresent(getIntent());
        BookingSelection bookingSelection = desdeBusqueda ? BookingSelection.from(getIntent()) : null;

        findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        ImageView ivFavorito = findViewById(R.id.iv_favorito);
        pintarFavorito(ivFavorito, com.example.proyecto_iotelito.data.FavoritosHoteles.esFavorito(this, hotel.id));
        ivFavorito.setOnClickListener(v -> {
            boolean ahoraFavorito = com.example.proyecto_iotelito.data.FavoritosHoteles.alternar(this, hotel.id);
            pintarFavorito(ivFavorito, ahoraFavorito);
            Toast.makeText(this,
                    ahoraFavorito ? "Agregado a favoritos" : "Quitado de favoritos",
                    Toast.LENGTH_SHORT).show();
        });

        ((TextView) findViewById(R.id.tv_title)).setText(hotel.name);
        ((TextView) findViewById(R.id.tv_nombre)).setText(hotel.name);
        TextView tvRating = findViewById(R.id.tv_rating);
        TextView tvOpiniones = findViewById(R.id.tv_opiniones);
        if (hotel.reviews > 0) {
            tvRating.setText(String.format(Locale.getDefault(), "%.1f", hotel.rating));
            tvOpiniones.setText(getString(R.string.opiniones, hotel.reviews));
            tvOpiniones.setVisibility(View.VISIBLE);
        } else {
            tvRating.setText("Sin calificaciones aún");
            tvOpiniones.setVisibility(View.GONE);
        }
        ((TextView) findViewById(R.id.tv_direccion)).setText(hotel.address);
        String desc = hotel.description == null ? "" : hotel.description.trim();
        if (desc.isEmpty()) {
            desc = "Alojamiento en " + (hotel.city == null || hotel.city.trim().isEmpty() ? "tu destino" : hotel.city.trim())
                    + " disponible para reservas en línea.";
        }
        String contact = desc;
        if (!hotel.contactPhone.isEmpty()) contact += "\n\nTeléfono: " + hotel.contactPhone;
        if (!hotel.contactEmail.isEmpty()) contact += "\nCorreo: " + hotel.contactEmail;
        ((TextView) findViewById(R.id.tv_descripcion)).setText(contact);

        findViewById(R.id.card_mapa).setOnClickListener(v -> abrirUbicacionEnMapa(hotel));

        poblarGaleria(hotel);
        poblarServicios(hotel);
        if (hotel.remote) cargarServiciosAdicionales(hotel.id);
        poblarAtracciones(hotel);

        findViewById(R.id.btn_ver_habitaciones).setOnClickListener(v -> {
            Intent intent = new Intent(this, OpcionesHabitacionesActivity.class);
            intent.putExtra(OpcionesHabitacionesActivity.EXTRA_HOTEL_ID, hotel.id);
            if (bookingSelection != null) bookingSelection.putInto(intent);
            startActivity(intent);
        });
        TextView habitaciones = findViewById(R.id.btn_ver_habitaciones);
        habitaciones.setEnabled(hotel.active && hotel.hasInventory);
        if (!hotel.active || !hotel.hasInventory) habitaciones.setText("Sin habitaciones disponibles");
        });
    }

    private void poblarGaleria(Hotel hotel) {
        LinearLayout galleryRow = findViewById(R.id.gallery_row);
        galleryRow.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < (hotel.photos.isEmpty() ? 4 : hotel.photos.size()); i++) {
            View photo = inflater.inflate(R.layout.item_gallery_photo, galleryRow, false);
            ((ImageView) photo.findViewById(R.id.iv_gallery_photo))
                    .setImageResource(HotelMedia.galleryImage(hotel.id, i));
            galleryRow.addView(photo);
            photo.findViewById(R.id.tv_photo_illustrative).setVisibility(!hotel.photos.isEmpty()
                    && com.example.proyecto_iotelito.data.SampleHotelGalleries.isIllustrative(hotel.photos.get(i))
                    ? View.VISIBLE : View.GONE);
            com.example.proyecto_iotelito.data.HotelImageLoader.show((ImageView) photo.findViewById(R.id.iv_gallery_photo),
                    hotel.photos.isEmpty() ? null : hotel.photos.get(i));
        }
    }

    private void pintarFavorito(ImageView icon, boolean favorito) {
        icon.setImageResource(favorito ? R.drawable.ic_favorite : R.drawable.ic_favorite_border);
        int color = favorito
                ? android.graphics.Color.parseColor("#E53935")
                : ContextCompat.getColor(this, R.color.io_text_secondary);
        icon.setImageTintList(ColorStateList.valueOf(color));
    }

    private void poblarServicios(Hotel hotel) {
        ChipGroup chipGroup = findViewById(R.id.services_grid);
        View titulo = findViewById(R.id.tv_titulo_servicios);
        chipGroup.removeAllViews();
        java.util.List<String> visibles = new java.util.ArrayList<>();
        if (hotel.services != null) {
            for (String item : hotel.services) {
                if (item == null || item.trim().isEmpty()) continue;
                // Evita contradecir servicios de pago (como Desayuno Buffet) en hoteles remotos importados.
                if (hotel.remote && item.toLowerCase(Locale.ROOT).contains("desayuno")) continue;
                visibles.add(item);
            }
        }
        boolean tieneServicios = !visibles.isEmpty();
        if (titulo != null) titulo.setVisibility(tieneServicios ? View.VISIBLE : View.GONE);
        chipGroup.setVisibility(tieneServicios ? View.VISIBLE : View.GONE);
        if (!tieneServicios) return;
        for (int i = 0; i < visibles.size(); i++) {
            chipGroup.addView(createServiceChip(visibles.get(i), SERVICE_ICONS[i % SERVICE_ICONS.length]));
        }
    }

    private void cargarServiciosAdicionales(int hotelId) {
        LinearLayout section = findViewById(R.id.additional_services);
        LinearLayout rows = findViewById(R.id.additional_services_rows);
        ClientLocalTasks.run(this, this, () -> HotelCatalogRepository.serviciosDisponibles(hotelId), services -> {
            if (services.isEmpty()) return;
            View tituloLegado = findViewById(R.id.tv_titulo_servicios);
            View chipsLegados = findViewById(R.id.services_grid);
            if (tituloLegado != null) tituloLegado.setVisibility(View.GONE);
            if (chipsLegados != null) chipsLegados.setVisibility(View.GONE);
            rows.removeAllViews();
            LayoutInflater inflater = LayoutInflater.from(this);
            for (Servicio service : services) {
                View row = inflater.inflate(R.layout.item_cliente_servicio_hotel, rows, false);
                ((TextView) row.findViewById(R.id.tv_servicio_catalogo_nombre)).setText(service.nombre);
                String precioTexto = service.precio <= 0
                        ? getString(R.string.servicio_gratuito)
                        : String.format(Locale.US, "S/ %,.2f", service.precio)
                                + (service.unidad == null || service.unidad.trim().isEmpty()
                                        ? "" : " / " + service.unidad.trim());
                ((TextView) row.findViewById(R.id.tv_servicio_catalogo_precio)).setText(precioTexto);
                TextView tvDesc = row.findViewById(R.id.tv_servicio_catalogo_descripcion);
                if (service.descripcion != null && !service.descripcion.trim().isEmpty()) {
                    tvDesc.setText(service.descripcion.trim());
                    tvDesc.setVisibility(View.VISIBLE);
                }
                if (service.fotoUrl != null) {
                    ImageView photo = row.findViewById(R.id.iv_servicio_catalogo_foto);
                    photo.setVisibility(View.VISIBLE);
                    HotelImageLoader.show(photo, service.fotoUrl);
                }
                rows.addView(row);
            }
            section.setVisibility(View.VISIBLE);
        });
    }

    private Chip createServiceChip(String label, int iconRes) {
        Chip chip = new Chip(this);
        chip.setText(label);
        chip.setTextSize(12);
        chip.setTextColor(ContextCompat.getColor(this, R.color.io_text_primary));
        chip.setChipIconResource(iconRes);
        chip.setChipIconTint(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.io_teal)));
        chip.setChipBackgroundColor(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.white)));
        chip.setChipStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(this, R.color.io_border)));
        chip.setChipStrokeWidth(1f);
        chip.setClickable(false);
        chip.setCheckable(false);
        chip.setEnsureMinTouchTargetSize(false);
        return chip;
    }

    /**
     * Carrusel horizontal de tarjetas con foto (Clase 01.3 - Vector Assets +
     * Material Cards): cada atracción cercana se ve como una mini "postal"
     * con distancia superpuesta, en vez de una simple lista de texto.
     */
    private void poblarAtracciones(Hotel hotel) {
        LinearLayout container = findViewById(R.id.attractions_row);
        View vacio = findViewById(R.id.tv_sin_atracciones);
        container.removeAllViews();
        if (hotel.attractions == null || hotel.attractions.length == 0) {
            if (vacio != null) vacio.setVisibility(View.VISIBLE);
            return;
        }
        if (vacio != null) vacio.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(this);
        for (int i = 0; i < hotel.attractions.length; i++) {
            Attraction attraction = hotel.attractions[i];
            View card = inflater.inflate(R.layout.item_atraccion_card, container, false);
            ((ImageView) card.findViewById(R.id.iv_foto_atraccion))
                    .setImageResource(HotelMedia.galleryImage(hotel.id, i + 1));
            TextView tvDist = card.findViewById(R.id.tv_distancia_atraccion);
            if (attraction.distance == null || attraction.distance.trim().isEmpty()) {
                tvDist.setVisibility(View.GONE);
            } else {
                tvDist.setText(attraction.distance);
                tvDist.setVisibility(View.VISIBLE);
            }
            ((TextView) card.findViewById(R.id.tv_nombre_atraccion)).setText(attraction.name);
            container.addView(card);
        }
    }

    /**
     * Abre la dirección del hotel en Google Maps (o el navegador si no hay
     * app de mapas instalada) mediante un Intent implícito: evita integrar
     * el SDK de Maps (API key, Play Services) para datos que aún son estáticos.
     */
    private void abrirUbicacionEnMapa(Hotel hotel) {
        String location = hotel.latitude != null && hotel.longitude != null
                ? hotel.latitude + "," + hotel.longitude : hotel.address;
        Uri uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=" + Uri.encode(location));
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.cd_ver_mapa, Toast.LENGTH_SHORT).show();
        }
    }

    private int dp(int value) {
        float density = getResources().getDisplayMetrics().density;
        return Math.round(value * density);
    }
}
