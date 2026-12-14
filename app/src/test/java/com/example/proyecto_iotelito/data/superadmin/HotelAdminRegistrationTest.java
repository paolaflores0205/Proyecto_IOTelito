package com.example.proyecto_iotelito.data.superadmin;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.*;

public class HotelAdminRegistrationTest {
    @Test public void datosValidosArmanPerfilDeAdministradorSinHotel() {
        Map<String, Object> p = HotelAdminRegistration.perfil("uidNuevo", " María José ", "Núñez Pérez", "DNI",
                "12345678", "987 654 321", " Admin.Hotel@Ejemplo.PE ", "uidSuper");
        assertEquals("uidNuevo", p.get("uid"));
        assertEquals("María José Núñez Pérez", p.get("name"));
        assertEquals("María José", p.get("firstNames"));
        assertEquals("Núñez Pérez", p.get("lastNames"));
        assertEquals("admin.hotel@ejemplo.pe", p.get("email"));
        assertEquals("987654321", p.get("phone"));
        assertEquals("HOTEL_ADMIN", p.get("role"));
        assertEquals(true, p.get("active"));
        assertTrue(p.containsKey("hotelId"));
        assertNull(p.get("hotelId"));
        assertEquals("uidSuper", p.get("updatedByUid"));
        assertFalse(p.containsKey("password"));
    }

    @Test public void marcaCadaCampoInvalido() {
        Map<String, String> errores = HotelAdminRegistration.errores("J", "", "DNI", "1234", "12345", "sin-arroba");
        assertEquals(5, errores.size());
        assertTrue(errores.keySet().containsAll(java.util.Arrays.asList("nombres", "apellidos", "documento", "telefono", "correo")));
    }

    @Test public void aceptaPasaporteYCarnetConLetras() {
        assertTrue(HotelAdminRegistration.errores("Ana", "Ríos", "Pasaporte", "ab12345", "912345678", "ana@hotel.pe").isEmpty());
        assertTrue(HotelAdminRegistration.errores("Ana", "Ríos", "Carnet de Extranjería", "X12345678", "912345678", "ana@hotel.pe").isEmpty());
        assertEquals("AB12345", HotelAdminRegistration.perfil("u", "Ana", "Ríos", "Pasaporte", "ab12345",
                "912345678", "ana@hotel.pe", "s").get("documentNumber"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void noPermiteQueElSuperadminSeRegistreASiMismo() {
        HotelAdminRegistration.perfil("mismo", "Ana", "Ríos", "DNI", "12345678", "912345678", "ana@hotel.pe", "mismo");
    }
}
