package com.example.proyecto_iotelito.ui.explorar;

import com.example.proyecto_iotelito.model.Hotel;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Catálogo estructurado de destinos (ciudades y zonas) al estilo Booking.com
 * y reglas compartidas de coincidencia con el catálogo real de hoteles.
 */
public final class CatalogoDestinos {

    public enum Tipo { CIUDAD, ZONA }

    public static final class DestinoOpcion {
        public final Tipo tipo;
        public final String titulo;
        public final String subtitulo;
        public final String valorSeleccionado;
        private final String textoBusqueda;

        public DestinoOpcion(Tipo tipo, String titulo, String subtitulo, String valorSeleccionado) {
            this.tipo = tipo;
            this.titulo = titulo;
            this.subtitulo = subtitulo;
            this.valorSeleccionado = valorSeleccionado;
            this.textoBusqueda = normalizar(titulo + " " + subtitulo + " " + valorSeleccionado);
        }

        public boolean coincideBusqueda(String consultaNormalizada) {
            if (consultaNormalizada.isEmpty()) return true;
            String[] tokens = consultaNormalizada.split("\\s+");
            for (String token : tokens) {
                if (!token.isEmpty() && !textoBusqueda.contains(token)) {
                    return false;
                }
            }
            return true;
        }
    }

    private static final String[][] CIUDADES_PREDEFINIDAS = {
            {"Lima", "Ciudad de Lima, Perú", "Lima, Perú"},
            {"Arequipa", "Ciudad de Arequipa, Perú", "Arequipa, Perú"},
            {"Cusco", "Ciudad de Cusco, Perú", "Cusco, Perú"},
            {"Paracas", "Ciudad de Paracas, Ica, Perú", "Paracas, Perú"},
            {"Trujillo", "Ciudad de Trujillo, La Libertad, Perú", "Trujillo, Perú"},
    };

    private static final String[][] ZONAS_LIMA = {
            {"Miraflores", "Zona en Lima, Perú", "Miraflores, Lima"},
            {"Barranco", "Zona en Lima, Perú", "Barranco, Lima"},
            {"San Isidro", "Zona en Lima, Perú", "San Isidro, Lima"},
            {"Surco", "Zona en Lima, Perú", "Surco, Lima"},
    };

    private static final String[] DISTRITOS_LIMA = {
            "san miguel", "miraflores", "barranco", "san isidro",
            "surco", "santiago de surco", "magdalena", "pueblo libre",
            "jesus maria", "la molina", "san borja", "chorrillos"
    };

    private CatalogoDestinos() {
    }

    /**
     * Lista de destinos para la pantalla principal (ciudades y zonas, sin hoteles individuales).
     */
    public static List<DestinoOpcion> construirOpciones(List<Hotel> hotelesActivos) {
        List<DestinoOpcion> opciones = new ArrayList<>(construirSoloCiudades(hotelesActivos));
        for (String[] zona : ZONAS_LIMA) {
            opciones.add(new DestinoOpcion(Tipo.ZONA, zona[0], zona[1], zona[2]));
        }
        return opciones;
    }

    /**
     * Lista estrictamente de ciudades para el buscador de "Todos los hoteles".
     */
    public static List<DestinoOpcion> construirSoloCiudades(List<Hotel> hotelesActivos) {
        Map<String, String> nombreCiudadReal = new LinkedHashMap<>();
        if (hotelesActivos != null) {
            for (Hotel hotel : hotelesActivos) {
                if (hotel == null || !hotel.active || hotel.city == null) continue;
                String ciudadLimpia = hotel.city.trim();
                if (!ciudadLimpia.isEmpty()) {
                    nombreCiudadReal.putIfAbsent(normalizar(ciudadLimpia), ciudadLimpia);
                }
            }
        }

        List<DestinoOpcion> opciones = new ArrayList<>();
        Map<String, Boolean> agregadas = new LinkedHashMap<>();

        for (String[] def : CIUDADES_PREDEFINIDAS) {
            String key = normalizar(def[0]);
            opciones.add(new DestinoOpcion(Tipo.CIUDAD, def[0], def[1], def[2]));
            agregadas.put(key, true);
        }

        for (Map.Entry<String, String> entry : nombreCiudadReal.entrySet()) {
            if (agregadas.containsKey(entry.getKey())) continue;
            String ciudad = entry.getValue();
            opciones.add(new DestinoOpcion(
                    Tipo.CIUDAD,
                    ciudad,
                    "Ciudad de " + ciudad + ", Perú",
                    ciudad + ", Perú"));
            agregadas.put(entry.getKey(), true);
        }

        return opciones;
    }

    public static List<DestinoOpcion> filtrar(List<DestinoOpcion> todas, String consulta) {
        String norm = normalizar(consulta);
        List<DestinoOpcion> resultado = new ArrayList<>();
        for (DestinoOpcion opcion : todas) {
            if (opcion.coincideBusqueda(norm)) {
                resultado.add(opcion);
            }
        }
        return resultado;
    }

    /**
     * Evalúa si un hotel coincide con el destino elegido (ej. "Arequipa, Perú",
     * "Ciudad de Arequipa, Perú" o "Miraflores, Lima").
     */
    public static boolean coincideConDestino(Hotel hotel, String destino) {
        if (hotel == null) return false;
        String consulta = normalizar(destino);
        if (consulta.isEmpty()) return true;

        String principal = extraerPrincipal(consulta);
        String ciudadHotel = normalizar(hotel.city);
        String nombreHotel = normalizar(hotel.name);
        String direccionHotel = normalizar(hotel.address);

        if (!ciudadHotel.isEmpty() && (principal.equals(ciudadHotel) || consulta.equals(ciudadHotel))) {
            return true;
        }

        for (String distrito : DISTRITOS_LIMA) {
            if (principal.equals(distrito) || consulta.startsWith(distrito + ",")) {
                return direccionHotel.contains(distrito) || nombreHotel.contains(distrito);
            }
        }

        String datosHotel = nombreHotel + " " + ciudadHotel + " " + direccionHotel;
        if (datosHotel.contains(principal)) {
            return true;
        }

        if (!ciudadHotel.isEmpty() && consulta.contains(ciudadHotel)) {
            return true;
        }

        return datosHotel.contains(consulta);
    }

    private static String extraerPrincipal(String consultaNormalizada) {
        String sinPrefijo = consultaNormalizada;
        if (sinPrefijo.startsWith("ciudad de ")) {
            sinPrefijo = sinPrefijo.substring("ciudad de ".length()).trim();
        } else if (sinPrefijo.startsWith("zona en ")) {
            sinPrefijo = sinPrefijo.substring("zona en ".length()).trim();
        } else if (sinPrefijo.startsWith("distrito de ")) {
            sinPrefijo = sinPrefijo.substring("distrito de ".length()).trim();
        }
        int coma = sinPrefijo.indexOf(',');
        if (coma > 0) {
            return sinPrefijo.substring(0, coma).trim();
        }
        return sinPrefijo;
    }

    public static String normalizar(String texto) {
        if (texto == null) return "";
        String sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return sinTildes.trim().toLowerCase(Locale.ROOT);
    }
}
