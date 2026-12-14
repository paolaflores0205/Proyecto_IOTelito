package com.example.proyecto_iotelito.data.hoteladmin;

import com.example.proyecto_iotelito.data.hoteladmin.OcupacionHabitaciones.Estado;
import com.example.proyecto_iotelito.model.hoteladmin.Habitacion;
import com.example.proyecto_iotelito.model.hoteladmin.ReservaAdmin;
import com.example.proyecto_iotelito.model.hoteladmin.ReservaAdmin.EstadoCheckout;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OcupacionHabitacionesTest {

    private static Habitacion hab(int id, String tipo, String codigo, boolean disponible) {
        return new Habitacion(id, 1, tipo, codigo, 30, 2, 0, 200, "", 0, disponible);
    }

    private static ReservaAdmin reserva(EstadoCheckout estado, Integer... roomIds) {
        ReservaAdmin r = new ReservaAdmin(1, 1, "Huésped", "Doc", "Doble · 101", "", 1, 200,
                false, estado, new ArrayList<>());
        r.roomIds.addAll(Arrays.asList(roomIds));
        return r;
    }

    private final List<Habitacion> hotel = Arrays.asList(
            hab(1, "Habitación Doble", "102", true),
            hab(2, "Suite", "Suite Misti", true),
            hab(3, "Habitación Doble", "101", true),
            hab(4, "habitación doble ", "201", false),
            hab(5, "Económica", "10", true));

    @Test public void hospedadoEsOcupadaYCheckoutPendienteSeDistingue() {
        Map<Integer, Estado> ocupacion = OcupacionHabitaciones.ocupacion(Arrays.asList(
                reserva(EstadoCheckout.HOSPEDADO, 1),
                reserva(EstadoCheckout.CHECKOUT_PENDIENTE, 2)), hotel);
        assertEquals(Estado.OCUPADA, ocupacion.get(1));
        assertEquals(Estado.EN_CHECKOUT, ocupacion.get(2));
        assertEquals(2, ocupacion.size());
    }

    @Test public void proximasYFinalizadasNoOcupan() {
        Map<Integer, Estado> ocupacion = OcupacionHabitaciones.ocupacion(Arrays.asList(
                reserva(EstadoCheckout.PROXIMA, 1),
                reserva(EstadoCheckout.FINALIZADA, 3)), hotel);
        assertTrue(ocupacion.isEmpty());
        assertEquals(Estado.LIBRE, OcupacionHabitaciones.estado(hotel.get(0), ocupacion));
    }

    @Test public void reservaConVariasHabitacionesOcupaTodas() {
        Map<Integer, Estado> ocupacion = OcupacionHabitaciones.ocupacion(
                Collections.singletonList(reserva(EstadoCheckout.HOSPEDADO, 1, 3)), hotel);
        assertEquals(Estado.OCUPADA, ocupacion.get(1));
        assertEquals(Estado.OCUPADA, ocupacion.get(3));
    }

    @Test public void checkoutPendienteGanaSobreOtraReservaHospedada() {
        Map<Integer, Estado> ocupacion = OcupacionHabitaciones.ocupacion(Arrays.asList(
                reserva(EstadoCheckout.CHECKOUT_PENDIENTE, 1),
                reserva(EstadoCheckout.HOSPEDADO, 1)), hotel);
        assertEquals(Estado.EN_CHECKOUT, ocupacion.get(1));
    }

    @Test public void reservaAntiguaSinRoomIdsSeEmparejaPorCodigo() {
        ReservaAdmin antigua = reserva(EstadoCheckout.HOSPEDADO);
        antigua.roomNumber = "101 y 102";
        Map<Integer, Estado> ocupacion = OcupacionHabitaciones.ocupacion(Collections.singletonList(antigua), hotel);
        assertEquals(Estado.OCUPADA, ocupacion.get(3));
        assertEquals(Estado.OCUPADA, ocupacion.get(1));

        antigua.roomNumber = "suite misti";
        ocupacion = OcupacionHabitaciones.ocupacion(Collections.singletonList(antigua), hotel);
        assertEquals(Estado.OCUPADA, ocupacion.get(2));
        assertEquals(1, ocupacion.size());
    }

    @Test public void deshabilitadaYSinDatos() {
        Habitacion deshabilitada = hotel.get(3);
        assertEquals(Estado.DESHABILITADA, OcupacionHabitaciones.estado(deshabilitada, Collections.emptyMap()));
        // Sin reservas leídas no se afirma que esté libre.
        assertEquals(Estado.SIN_DATOS, OcupacionHabitaciones.estado(hotel.get(0), null));
        assertEquals(Estado.DESHABILITADA, OcupacionHabitaciones.estado(deshabilitada, null));
        // Un huésped manda aunque la habitación esté deshabilitada.
        Map<Integer, Estado> ocupacion = OcupacionHabitaciones.ocupacion(
                Collections.singletonList(reserva(EstadoCheckout.HOSPEDADO, 4)), hotel);
        assertEquals(Estado.OCUPADA, OcupacionHabitaciones.estado(deshabilitada, ocupacion));
    }

    @Test public void agrupaPorTipoSinDistinguirMayusculasYOrdenaCodigos() {
        Map<String, List<Habitacion>> grupos = OcupacionHabitaciones.porTipo(hotel);
        assertEquals(Arrays.asList("Económica", "Habitación Doble", "Suite"), new ArrayList<>(grupos.keySet()));
        List<Habitacion> dobles = grupos.get("Habitación Doble");
        assertEquals(3, dobles.size());
        assertEquals("101", dobles.get(0).nombreCodigo);
        assertEquals("102", dobles.get(1).nombreCodigo);
        assertEquals("201", dobles.get(2).nombreCodigo);
    }

    @Test public void tituloSegunCodigo() {
        assertEquals("Hab. 310", OcupacionHabitaciones.titulo(hab(9, "Suite", "310", true)));
        assertEquals("Hab. 12B", OcupacionHabitaciones.titulo(hab(9, "Suite", "12B", true)));
        assertEquals("Suite Misti", OcupacionHabitaciones.titulo(hab(9, "Suite", "Suite Misti", true)));
        assertEquals("Suite", OcupacionHabitaciones.titulo(hab(9, "Suite", " ", true)));
        assertFalse(OcupacionHabitaciones.titulo(hab(9, "Suite", "310", true)).isEmpty());
    }

    @Test public void resumenCuentaComoLasEtiquetasDeLaLista() {
        // 1 hospedada, 2 en checkout, una reserva a una habitación eliminada (99) y otra próxima.
        OcupacionHabitaciones.Resumen resumen = OcupacionHabitaciones.resumen(hotel, Arrays.asList(
                reserva(EstadoCheckout.HOSPEDADO, 1),
                reserva(EstadoCheckout.CHECKOUT_PENDIENTE, 2),
                reserva(EstadoCheckout.HOSPEDADO, 99),
                reserva(EstadoCheckout.PROXIMA, 3)));
        assertEquals(2, resumen.ocupadas);
        assertEquals(2, resumen.disponibles); // 3 y 5; la 4 está deshabilitada
        assertEquals(50, resumen.porcentajeOcupacion());
    }

    @Test public void resumenSinHuespedesYDeshabilitadaOcupada() {
        OcupacionHabitaciones.Resumen vacio = OcupacionHabitaciones.resumen(hotel, Collections.emptyList());
        assertEquals(0, vacio.ocupadas);
        assertEquals(4, vacio.disponibles);
        assertEquals(0, vacio.porcentajeOcupacion());

        OcupacionHabitaciones.Resumen conDeshabilitada = OcupacionHabitaciones.resumen(hotel,
                Collections.singletonList(reserva(EstadoCheckout.HOSPEDADO, 4)));
        assertEquals(1, conDeshabilitada.ocupadas);
        assertEquals(4, conDeshabilitada.disponibles);
        assertEquals(20, conDeshabilitada.porcentajeOcupacion());

        OcupacionHabitaciones.Resumen sinHabitaciones = OcupacionHabitaciones.resumen(
                Collections.emptyList(), Collections.singletonList(reserva(EstadoCheckout.HOSPEDADO, 1)));
        assertEquals(0, sinHabitaciones.ocupadas);
        assertEquals(0, sinHabitaciones.porcentajeOcupacion());
    }
}
