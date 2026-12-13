package com.example.proyecto_iotelito.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

/**
 * Persistencia local por usuario para los hoteles marcados como favoritos.
 */
public final class FavoritosHoteles {

    private static final String PREFS = "client_favorite_hotels";

    private FavoritosHoteles() {
    }

    private static String clave(int hotelId) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        String uid = user == null ? "local" : user.getUid();
        return uid + ":" + hotelId;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean esFavorito(Context context, int hotelId) {
        return prefs(context).getBoolean(clave(hotelId), false);
    }

    public static boolean alternar(Context context, int hotelId) {
        boolean nuevo = !esFavorito(context, hotelId);
        prefs(context).edit().putBoolean(clave(hotelId), nuevo).apply();
        return nuevo;
    }
}
