package com.example.proyecto_iotelito.data.hoteladmin;

import com.example.proyecto_iotelito.model.hoteladmin.Habitacion;
import com.example.proyecto_iotelito.model.hoteladmin.ReservaAdmin;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ocupación de hoy de cada habitación y agrupación por tipo para la pantalla de
 * Habitaciones del administrador. Sin dependencias de Android para poder probarla.
 */
public final class OcupacionHabitaciones {
    private OcupacionHabitaciones() { }

    /**
     * OCUPADA y EN_CHECKOUT tienen un huésped hoy. SIN_DATOS se usa mientras no se
     * pudieron leer las reservas: en ese caso no se afirma que la habitación esté libre.
     */
    public enum Estado { OCUPADA, EN_CHECKOUT, LIBRE, DESHABILITADA, SIN_DATOS }

    /**
     * Habitaciones con un huésped hoy, con la misma regla que la pestaña Reservas:
     * "Hospedado" → OCUPADA y "Checkout pendiente" → EN_CHECKOUT. Si una habitación
     * aparece en ambas, gana EN_CHECKOUT porque es la que espera una acción del hotel.
     */
    public static Map<Integer, Estado> ocupacion(List<ReservaAdmin> reservas, List<Habitacion> habitaciones) {
        Map<Integer, Estado> resultado = new HashMap<>();
        if (reservas == null || habitaciones == null) return resultado;
        for (ReservaAdmin reserva : reservas) {
            if (reserva == null) continue;
            Estado estado;
            if (reserva.estado == ReservaAdmin.EstadoCheckout.HOSPEDADO) estado = Estado.OCUPADA;
            else if (reserva.estado == ReservaAdmin.EstadoCheckout.CHECKOUT_PENDIENTE) estado = Estado.EN_CHECKOUT;
            else continue;
            for (int id : habitacionesDe(reserva, habitaciones)) {
                if (resultado.get(id) != Estado.EN_CHECKOUT) resultado.put(id, estado);
            }
        }
        return resultado;
    }

    /** Estado que se muestra en la tarjeta. {@code ocupacion} es null si aún no se conocen las reservas. */
    public static Estado estado(Habitacion habitacion, Map<Integer, Estado> ocupacion) {
        if (ocupacion != null) {
            Estado conHuesped = ocupacion.get(habitacion.id);
            if (conHuesped != null) return conHuesped; // un huésped manda aunque esté deshabilitada
        }
        if (!habitacion.disponible) return Estado.DESHABILITADA;
        return ocupacion == null ? Estado.SIN_DATOS : Estado.LIBRE;
    }

    /** Números del "Resumen de hoy" del panel, coherentes con las etiquetas de la lista. */
    public static final class Resumen {
        /** Habitaciones con huésped hoy ("Ocupada" o "Checkout pendiente"). */
        public final int ocupadas;
        /** Habitaciones habilitadas sin huésped hoy ("Libre"). */
        public final int disponibles;

        Resumen(int ocupadas, int disponibles) {
            this.ocupadas = ocupadas;
            this.disponibles = disponibles;
        }

        /** Ocupadas sobre las habitaciones en servicio (ocupadas + disponibles), redondeado. */
        public int porcentajeOcupacion() {
            int total = ocupadas + disponibles;
            return total == 0 ? 0 : Math.round(ocupadas * 100f / total);
        }
    }

    /**
     * Cuenta sobre las habitaciones del hotel (no sobre las reservas), para que una
     * reserva que apunte a una habitación eliminada no infle el total. Las deshabilitadas
     * sin huésped no cuentan como disponibles.
     */
    public static Resumen resumen(List<Habitacion> habitaciones, List<ReservaAdmin> reservas) {
        Map<Integer, Estado> ocupacion = ocupacion(reservas, habitaciones);
        int ocupadas = 0, disponibles = 0;
        if (habitaciones != null) {
            for (Habitacion habitacion : habitaciones) {
                Estado estado = estado(habitacion, ocupacion);
                if (estado == Estado.OCUPADA || estado == Estado.EN_CHECKOUT) ocupadas++;
                else if (estado == Estado.LIBRE) disponibles++;
            }
        }
        return new Resumen(ocupadas, disponibles);
    }

    /** Agrupa por tipo (orden alfabético, sin distinguir mayúsculas) y, dentro, por código. */
    public static Map<String, List<Habitacion>> porTipo(List<Habitacion> habitaciones) {
        List<Habitacion> ordenadas = new ArrayList<>(habitaciones);
        ordenadas.sort(Comparator.comparing((Habitacion h) -> claveTipo(h.tipo))
                .thenComparing((a, b) -> compararCodigos(a.nombreCodigo, b.nombreCodigo)));
        Map<String, List<Habitacion>> grupos = new LinkedHashMap<>();
        Map<String, String> nombrePorClave = new HashMap<>();
        for (Habitacion habitacion : ordenadas) {
            String clave = claveTipo(habitacion.tipo);
            String nombre = nombrePorClave.get(clave);
            if (nombre == null) {
                nombre = clave.isEmpty() ? "Sin tipo" : habitacion.tipo.trim();
                nombrePorClave.put(clave, nombre);
                grupos.put(nombre, new ArrayList<>());
            }
            grupos.get(nombre).add(habitacion);
        }
        return grupos;
    }

    /** Un código numérico como "310" se muestra "Hab. 310"; un nombre se deja igual. */
    public static String titulo(Habitacion habitacion) {
        String codigo = habitacion.nombreCodigo == null ? "" : habitacion.nombreCodigo.trim();
        if (codigo.isEmpty()) return habitacion.tipo == null ? "" : habitacion.tipo.trim();
        return codigo.matches("\\d+[A-Za-z]?") ? "Hab. " + codigo : codigo;
    }

    /** IDs de habitación de la reserva; las reservas antiguas sin roomIds se comparan por código. */
    private static List<Integer> habitacionesDe(ReservaAdmin reserva, List<Habitacion> habitaciones) {
        if (!reserva.roomIds.isEmpty()) return reserva.roomIds;
        List<Integer> ids = new ArrayList<>();
        if (reserva.roomNumber == null) return ids;
        // roomNumber puede ser "310", "101, 102" o "101 y 102".
        for (String codigo : reserva.roomNumber.split(",|\\s+y\\s+")) {
            String buscado = codigo.trim();
            if (buscado.isEmpty()) continue;
            for (Habitacion habitacion : habitaciones) {
                if (habitacion.nombreCodigo != null && habitacion.nombreCodigo.trim().equalsIgnoreCase(buscado)) {
                    ids.add(habitacion.id);
                }
            }
        }
        return ids;
    }

    private static String claveTipo(String tipo) {
        return tipo == null ? "" : tipo.trim().toLowerCase(Locale.ROOT);
    }

    private static int compararCodigos(String a, String b) {
        String x = a == null ? "" : a.trim(), y = b == null ? "" : b.trim();
        if (x.matches("\\d{1,9}") && y.matches("\\d{1,9}")) {
            return Integer.compare(Integer.parseInt(x), Integer.parseInt(y));
        }
        return x.compareToIgnoreCase(y);
    }
}
