package com.example.proyecto_iotelito.ui.taxi;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.SessionRepository;
import com.example.proyecto_iotelito.data.TaxiRepository;
import com.example.proyecto_iotelito.model.auth.UserRole;
import com.example.proyecto_iotelito.ui.common.MapaRuta;
import com.example.proyecto_iotelito.ui.taxista.ChatPasajeroTaxistaActivity;

import org.json.JSONObject;
import org.osmdroid.config.Configuration;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

public class SeguimientoTaxiActivity extends TaxiServiceScreen {
    private MapView map;
    private Marker driver;
    private boolean centered, lugares;
    private MapaRuta ruta;
    private String resumenRuta;
    private int formatoRuta = R.string.mapa_ruta_al_hotel;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Configuration.getInstance()
                .setUserAgentValue(
                        "IoTelito/"
                                + com.example.proyecto_iotelito.BuildConfig.VERSION_NAME
                                + " (Android;"
                                + " https://github.com/paolaflores0205/Proyecto_IOTelito)");
        Configuration.getInstance()
                .setExpirationExtendedDuration(java.util.concurrent.TimeUnit.DAYS.toMillis(7));
        setContentView(R.layout.activity_seguimiento_taxi);
        ((TextView) findViewById(R.id.tv_title)).setText(R.string.taxi_api_map_title);
        map = findViewById(R.id.taxi_map);
        map.setTileSource(
                new org.osmdroid.tileprovider.tilesource.XYTileSource(
                        "OpenStreetMap",
                        0,
                        19,
                        256,
                        ".png",
                        new String[] {"https://tile.openstreetmap.org/"},
                        getString(R.string.taxi_api_attribution)));
        map.setMultiTouchControls(true);
        map.getController().setZoom(15.0);
        ruta = new MapaRuta(this, map);
        ruta.alResumen(texto -> {
            resumenRuta = texto;
            pintarInfo();
        });
        findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_ver_qr)
                .setOnClickListener(v -> startActivity(intent(CodigoQrTaxiActivity.class)));
        findViewById(R.id.taxi_map_rate)
                .setOnClickListener(v -> startActivity(intent(CalificarTaxiActivity.class)));
        observeService();
    }

    protected void render(JSONObject s) {
        JSONObject p = s.optJSONObject("taxista"), u = s.optJSONObject("ubicacion");
        String estado = s.optString("estado");
        TextView tvEstadoPill = findViewById(R.id.tv_taxi_estado_pill);
        tvEstadoPill.setText(etiquetaEstado(estado));

        TextView tvNombre = findViewById(R.id.tv_conductor_nombre);
        TextView tvInfo = findViewById(R.id.taxi_map_info);
        TextView tvIniciales = findViewById(R.id.tv_conductor_iniciales);
        View ivIcono = findViewById(R.id.iv_conductor_icono);
        View ratingPill = findViewById(R.id.layout_rating_pill);
        TextView tvRating = findViewById(R.id.tv_conductor_rating);

        if (p != null) {
            String nombre = (p.optString("nombres") + " " + p.optString("apellidos")).trim();
            tvNombre.setText(nombre.isEmpty() ? "Taxista asignado" : nombre);
            tvIniciales.setText(iniciales(nombre));
            tvIniciales.setVisibility(View.VISIBLE);
            ivIcono.setVisibility(View.GONE);

            JSONObject car = p.optJSONObject("vehiculo");
            String modelo = car == null ? "" : (car.optString("marca") + " " + car.optString("modelo")).trim();
            String placa = car == null ? "" : car.optString("placa").trim();
            String vehiculoTexto = modelo.isEmpty() ? placa
                    : (placa.isEmpty() ? modelo : modelo + " · " + placa);
            tvInfo.setText(vehiculoTexto.isEmpty() ? "Vehículo asignado" : vehiculoTexto);

            double calif = p.optDouble("calificacion", 0);
            ratingPill.setVisibility(View.VISIBLE);
            tvRating.setText(calif > 0
                    ? String.format(java.util.Locale.US, "%.1f", calif)
                    : "Nuevo");
        } else {
            tvNombre.setText(R.string.taxi_hero_solicitado);
            tvInfo.setText(R.string.taxi_api_wait_location);
            tvIniciales.setVisibility(View.GONE);
            ivIcono.setVisibility(View.VISIBLE);
            ratingPill.setVisibility(View.GONE);
        }

        boolean activo = !"FINALIZADO".equals(estado) && !"CANCELADO".equals(estado);
        if (activo && !lugares) {
            // El taxi va al hotel; en el traslado, al aeropuerto. Sin taxi asignado se ve hotel → aeropuerto.
            JSONObject hotel = s.optJSONObject("hotel"), aeropuerto = s.optJSONObject("aeropuerto");
            ruta.lugares(hotel == null ? 0 : hotel.optInt("id"),
                    aeropuerto == null ? null : aeropuerto.optString("codigo", null),
                    aeropuerto == null ? null : aeropuerto.optString("nombre", null));
            lugares = true;
        }
        boolean alHotel = p != null && ("ASIGNADO".equals(estado) || "EN_CAMINO".equals(estado));
        int formato = alHotel ? R.string.mapa_ruta_al_hotel : R.string.mapa_ruta_al_aeropuerto;
        if (formato != formatoRuta || !activo) resumenRuta = null;
        formatoRuta = formato;
        ruta.haciaHotel(alHotel);

        TextView tvActualizacion = findViewById(R.id.tv_taxi_actualizacion);
        if (u == null) {
            tvActualizacion.setText(activo ? "Esperando GPS…" : "Viaje cerrado");
        } else {
            GeoPoint point = new GeoPoint(u.optDouble("lat"), u.optDouble("lng"));
            if (driver == null) {
                driver = new Marker(map);
                driver.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
                driver.setTitle("Tu taxista");
                android.graphics.drawable.Drawable icon =
                        androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_taxi);
                if (icon != null) icon.setTint(getColor(R.color.io_teal));
                driver.setIcon(icon);
                map.getOverlays().add(driver);
            }
            driver.setPosition(point);
            if (activo) ruta.taxi(point.getLatitude(), point.getLongitude());
            if (!centered) {
                map.getController().setCenter(point);
                centered = true;
            }
            map.invalidate();
            try {
                tvActualizacion.setText(
                        "GPS "
                                + java.time.Instant.parse(u.optString("registradaEn"))
                                        .atZone(java.time.ZoneId.of("America/Lima"))
                                        .format(
                                                java.time.format.DateTimeFormatter.ofPattern(
                                                        "HH:mm:ss")));
            } catch (Exception ignored) {
                tvActualizacion.setText("GPS activo");
            }
        }
        pintarInfo();
        boolean done = "FINALIZADO".equals(estado);
        boolean rated = !s.isNull("calificacion");
        findViewById(R.id.taxi_map_rate).setVisibility(done && !rated ? View.VISIBLE : View.GONE);
        View btnQr = findViewById(R.id.btn_ver_qr);
        btnQr.setEnabled(p != null && !done);
        btnQr.setVisibility(done ? View.GONE : View.VISIBLE);
        View chat = findViewById(R.id.taxi_map_chat);
        var usuario = SessionRepository.obtener(this);
        boolean cliente = usuario != null && usuario.getRole() == UserRole.CLIENT;
        chat.setVisibility(p != null && cliente ? View.VISIBLE : View.GONE);
        if (p != null && cliente) {
            String nombre = (p.optString("nombres") + " " + p.optString("apellidos")).trim();
            chat.setOnClickListener(v -> startActivity(ChatPasajeroTaxistaActivity.createIntent(this, nombre, null)
                    .putExtra(TaxiRepository.EXTRA_ID, serviceId)));
        }
    }

    private void pintarInfo() {
        TextView tvRuta = findViewById(R.id.tv_ruta_resumen);
        if (resumenRuta != null && !resumenRuta.trim().isEmpty()) {
            tvRuta.setText(getString(formatoRuta, resumenRuta));
            tvRuta.setVisibility(View.VISIBLE);
        } else {
            tvRuta.setVisibility(View.GONE);
        }
    }

    private String etiquetaEstado(String estado) {
        if (estado == null) return "Solicitado";
        switch (estado) {
            case "ASIGNADO": return "Taxista asignado";
            case "EN_CAMINO": return "En camino al hotel";
            case "EN_TRASLADO": return "En traslado al aeropuerto";
            case "FINALIZADO": return "Viaje finalizado";
            case "CANCELADO": return "Cancelado";
            default: return "Buscando taxista";
        }
    }

    private String iniciales(String nombre) {
        if (nombre == null || nombre.trim().isEmpty()) return "TX";
        String[] partes = nombre.trim().split("\\s+");
        String ini = partes.length >= 2
                ? ("" + partes[0].charAt(0) + partes[1].charAt(0))
                : partes[0].substring(0, Math.min(2, partes[0].length()));
        return ini.toUpperCase(java.util.Locale.ROOT);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (map != null) map.onResume();
    }

    @Override
    protected void onPause() {
        if (map != null) map.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (ruta != null) ruta.cerrar();
        if (map != null) map.onDetach();
        super.onDestroy();
    }
}
