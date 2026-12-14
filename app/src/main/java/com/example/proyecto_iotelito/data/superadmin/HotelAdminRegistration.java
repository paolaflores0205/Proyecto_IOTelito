package com.example.proyecto_iotelito.data.superadmin;

import com.example.proyecto_iotelito.data.ClientProfileCodec;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Datos del alta de un administrador de hotel por el superadmin. Mismas validaciones que
 * firestore.rules (newHotelAdmin); sin Android para poder probarlo en pruebas unitarias.
 */
public final class HotelAdminRegistration {
    private static final String EMAIL = "[^@\\s]+@[^@\\s]+\\.[^@\\s]+";

    private HotelAdminRegistration() { }

    /** Un error por campo ("nombres", "apellidos", "documento", "telefono", "correo"); vacío si todo es válido. */
    public static Map<String, String> errores(String nombres, String apellidos, String tipoDocumento,
                                              String numeroDocumento, String telefono, String correo) {
        Map<String, String> errores = new LinkedHashMap<>();
        Map<String, String> basicos = ClientProfileCodec.erroresEditables(texto(nombres), texto(apellidos),
                texto(telefono), "domicilio no aplica");
        if (basicos.containsKey("nombres")) errores.put("nombres", "Ingresa los nombres: solo letras, de 2 a 80.");
        if (basicos.containsKey("apellidos")) errores.put("apellidos", "Ingresa los apellidos: solo letras, de 2 a 79.");
        try {
            ClientProfileCodec.validarDocumento(texto(tipoDocumento), documento(numeroDocumento));
        } catch (IllegalArgumentException error) {
            errores.put("documento", error.getMessage());
        }
        if (basicos.containsKey("telefono")) errores.put("telefono", basicos.get("telefono"));
        String email = correo(correo);
        if (email.length() > 254 || !email.matches(EMAIL)) errores.put("correo", "Ingresa un correo válido, por ejemplo admin@hotel.pe.");
        return errores;
    }

    /** Perfil para users/{uid} sin marcas de tiempo; lanza IllegalArgumentException si algún dato no es válido. */
    public static Map<String, Object> perfil(String uid, String nombres, String apellidos, String tipoDocumento,
                                             String numeroDocumento, String telefono, String correo, String actorUid) {
        Map<String, String> errores = errores(nombres, apellidos, tipoDocumento, numeroDocumento, telefono, correo);
        if (!errores.isEmpty()) throw new IllegalArgumentException(errores.values().iterator().next());
        if (uid == null || uid.isEmpty() || actorUid == null || actorUid.isEmpty() || uid.equals(actorUid))
            throw new IllegalArgumentException("No se pudo identificar la cuenta nueva.");
        String first = texto(nombres), last = texto(apellidos);
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("name", first + " " + last);
        data.put("firstNames", first);
        data.put("lastNames", last);
        data.put("email", correo(correo));
        data.put("documentType", texto(tipoDocumento));
        data.put("documentNumber", documento(numeroDocumento));
        data.put("phone", texto(telefono).replace(" ", ""));
        data.put("role", "HOTEL_ADMIN");
        data.put("active", true);
        data.put("hotelId", null);
        data.put("updatedByUid", actorUid);
        return data;
    }

    public static String correo(String value) { return texto(value).toLowerCase(Locale.ROOT); }

    private static String documento(String value) { return texto(value).toUpperCase(Locale.ROOT); }

    private static String texto(String value) { return value == null ? "" : value.trim(); }
}
