package com.iotelito.taxiweb.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.sql.Timestamp;
import java.util.*;

@Service
public class ReportesTaxistasService {
    private final JdbcTemplate db;
    public ReportesTaxistasService(JdbcTemplate db) { this.db = db; }

    // Seed records are retained in the database, but not counted as production activity.
    private static final String USERS = "u.correo NOT LIKE '%.demo@iotelito.com'";
    private static final String TRIPS = " FROM servicios_taxi s JOIN solicitudes_taxi p ON p.id=s.solicitud_id "
            + "JOIN taxistas t ON t.id=s.taxista_id JOIN usuarios u ON u.id=t.usuario_id "
            + "WHERE " + USERS + " AND p.cliente_uid NOT LIKE 'demo-%' ";

    public record Dia(LocalDate fecha, long cantidad, double altura) {}
    public record Grupo(String nombre, long cantidad, double porcentaje) {}
    public record Rendimiento(long servicios, Double calificacion) {}

    public Rendimiento rendimiento(long taxistaId) {
        Long servicios = db.queryForObject("SELECT COUNT(*)" + TRIPS + " AND t.id=? AND s.estado='FINALIZADO'", Long.class, taxistaId);
        Double promedio = db.queryForObject("SELECT AVG(c.puntuacion) FROM calificaciones_taxista c JOIN servicios_taxi s ON s.id=c.servicio_taxi_id "
                + "JOIN solicitudes_taxi p ON p.id=s.solicitud_id JOIN taxistas t ON t.id=s.taxista_id JOIN usuarios u ON u.id=t.usuario_id "
                + "WHERE " + USERS + " AND p.cliente_uid NOT LIKE 'demo-%' AND t.id=?", Double.class, taxistaId);
        return new Rendimiento(servicios, promedio);
    }
    public record Resumen(long servicios, long finalizados, Double calificacion, long valoraciones,
                          long activos, long inactivos, long pendientes, long rechazados,
                          List<Dia> dias, List<Grupo> estados, List<Grupo> destinos) {}

    @Transactional(readOnly = true)
    public Resumen consultar(LocalDate hoy) {
        long servicios = numero("SELECT COUNT(*)" + TRIPS);
        long finalizados = numero("SELECT COUNT(*)" + TRIPS + " AND s.estado='FINALIZADO'");
        String drivers = " FROM taxistas t JOIN usuarios u ON u.id=t.usuario_id WHERE " + USERS;
        long activos = numero("SELECT COUNT(*)" + drivers + " AND t.estado_solicitud='APROBADO' AND u.activo=TRUE AND t.disponible=TRUE");
        long aprobados = numero("SELECT COUNT(*)" + drivers + " AND t.estado_solicitud='APROBADO'");
        long pendientes = numero("SELECT COUNT(*)" + drivers + " AND t.estado_solicitud='PENDIENTE'");
        long rechazados = numero("SELECT COUNT(*)" + drivers + " AND t.estado_solicitud='RECHAZADO'");
        long valoraciones = numero("SELECT COUNT(*) FROM calificaciones_taxista c JOIN servicios_taxi s ON s.id=c.servicio_taxi_id "
                + "JOIN solicitudes_taxi p ON p.id=s.solicitud_id JOIN taxistas t ON t.id=s.taxista_id JOIN usuarios u ON u.id=t.usuario_id "
                + "WHERE " + USERS + " AND p.cliente_uid NOT LIKE 'demo-%'");
        Double calificacion = db.queryForObject("SELECT AVG(c.puntuacion) FROM calificaciones_taxista c "
                + "JOIN servicios_taxi s ON s.id=c.servicio_taxi_id JOIN solicitudes_taxi p ON p.id=s.solicitud_id "
                + "JOIN taxistas t ON t.id=s.taxista_id JOIN usuarios u ON u.id=t.usuario_id "
                + "WHERE " + USERS + " AND p.cliente_uid NOT LIKE 'demo-%'", Double.class);
        Map<LocalDate, Long> cantidades = new HashMap<>();
        db.query("SELECT CAST(s.hora_aceptacion AS DATE) dia, COUNT(*) cantidad" + TRIPS
                + " AND s.hora_aceptacion>=? AND s.hora_aceptacion<? GROUP BY CAST(s.hora_aceptacion AS DATE)",
                rs -> { cantidades.put(rs.getDate("dia").toLocalDate(), rs.getLong("cantidad")); },
                Timestamp.valueOf(hoy.minusDays(13).atStartOfDay()), Timestamp.valueOf(hoy.plusDays(1).atStartOfDay()));
        long maximo = Math.max(1, cantidades.values().stream().mapToLong(Long::longValue).max().orElse(0));
        List<Dia> dias = hoy.minusDays(13).datesUntil(hoy.plusDays(1)).map(d -> {
            long n = cantidades.getOrDefault(d, 0L);
            return new Dia(d, n, n * 100.0 / maximo);
        }).toList();
        long total = aprobados + pendientes + rechazados;
        List<Grupo> estados = List.of(grupo("Activos", activos, total), grupo("Inactivos", aprobados-activos, total),
                grupo("Pendientes", pendientes, total), grupo("Rechazados", rechazados, total));
        List<Grupo> destinos = db.query("SELECT p.aeropuerto_codigo destino, COUNT(*) cantidad" + TRIPS
                + " GROUP BY p.aeropuerto_codigo ORDER BY cantidad DESC", (rs, i) -> grupo(rs.getString("destino"), rs.getLong("cantidad"), servicios));
        return new Resumen(servicios, finalizados, calificacion, valoraciones, activos, aprobados-activos,
                pendientes, rechazados, dias, estados, destinos);
    }
    private long numero(String sql) { return db.queryForObject(sql, Long.class); }
    private static Grupo grupo(String nombre, long cantidad, long total) {
        return new Grupo(nombre, cantidad, total == 0 ? 0 : Math.round(cantidad * 1000.0 / total) / 10.0);
    }
}
