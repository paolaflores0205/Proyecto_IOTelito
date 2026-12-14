package com.example.proyecto_iotelito.data.superadmin;

import android.content.Context;

import androidx.annotation.VisibleForTesting;

import com.example.proyecto_iotelito.model.auth.RemoteUserProfile;
import com.example.proyecto_iotelito.model.auth.UserRole;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.security.SecureRandom;
import java.util.Map;

/**
 * Alta de administradores de hotel desde el superadmin sin cerrar su sesión.
 *
 * La cuenta de Authentication se crea en una instancia secundaria de Firebase (createUser
 * deja logueado al usuario nuevo y no al superadmin). La contraseña inicial es aleatoria y
 * nadie la conoce: el administrador recibe un correo para crear la suya. El perfil y el log
 * se escriben con la sesión del superadmin en una sola transacción, validada por las reglas.
 */
public final class FirebaseHotelAdminRegistrar {
    public interface Callback {
        /** error es null si se registró; aviso no es null si el correo para crear la contraseña no salió. */
        void complete(String uid, String error, String aviso);
    }

    private static final String APP_NAME = "registroAdministradores";
    /** Solo para pruebas con el emulador de Authentication ("host:puerto"). */
    @VisibleForTesting public static String authEmulator;

    private FirebaseHotelAdminRegistrar() { }

    public static void registrar(Context context, String nombres, String apellidos, String tipoDocumento,
                                 String numeroDocumento, String telefono, String correo, Callback callback) {
        FirebaseUser actor = FirebaseAuth.getInstance().getCurrentUser();
        if (actor == null) { callback.complete(null, "Tu sesión expiró. Vuelve a iniciar sesión.", null); return; }
        String actorUid = actor.getUid();
        String email = HotelAdminRegistration.correo(correo);
        try {
            HotelAdminRegistration.perfil("validacion", nombres, apellidos, tipoDocumento, numeroDocumento,
                    telefono, correo, actorUid);
        } catch (IllegalArgumentException error) {
            callback.complete(null, error.getMessage(), null); return;
        }
        FirebaseAuth secundaria = FirebaseAuth.getInstance(app(context));
        secundaria.signOut();
        secundaria.createUserWithEmailAndPassword(email, claveInicial())
                .addOnFailureListener(error -> callback.complete(null,
                        error instanceof FirebaseAuthUserCollisionException
                                ? "Ya existe una cuenta con ese correo."
                                : error instanceof FirebaseNetworkException
                                ? "Sin conexión. Revisa tu internet e inténtalo de nuevo."
                                : "No se pudo crear la cuenta. Inténtalo de nuevo.", null))
                .addOnSuccessListener(result -> {
                    FirebaseUser nuevo = result.getUser();
                    if (nuevo == null) { secundaria.signOut(); callback.complete(null, "No se pudo crear la cuenta.", null); return; }
                    String uid = nuevo.getUid();
                    Map<String, Object> perfil = HotelAdminRegistration.perfil(uid, nombres, apellidos, tipoDocumento,
                            numeroDocumento, telefono, nuevo.getEmail() == null ? email : nuevo.getEmail(), actorUid);
                    perfil.put("createdAt", FieldValue.serverTimestamp());
                    perfil.put("updatedAt", FieldValue.serverTimestamp());
                    FirebaseFirestore db = FirebaseFirestore.getInstance();
                    DocumentReference actorRef = db.collection("users").document(actorUid);
                    DocumentReference nuevoRef = db.collection("users").document(uid);
                    db.runTransaction(tx -> {
                        DocumentSnapshot actorDoc = tx.get(actorRef);
                        RemoteUserProfile owner = RemoteUserProfile.parse(actorUid, actorDoc.getData());
                        if (!owner.active || owner.role != UserRole.SUPERADMIN)
                            throw new IllegalArgumentException("Esta operación requiere un superadmin activo.");
                        if (tx.get(nuevoRef).exists())
                            throw new IllegalArgumentException("Ya existe un perfil para esa cuenta.");
                        tx.set(nuevoRef, perfil);
                        FirebaseAdminEvents.append(tx, db, actorUid, "USER_CREATED", "users", uid);
                        return null;
                    }).addOnSuccessListener(unused -> {
                        secundaria.signOut();
                        FirebaseAuth.getInstance().sendPasswordResetEmail(email).addOnCompleteListener(envio ->
                                callback.complete(uid, null, envio.isSuccessful() ? null
                                        : "No se pudo enviar el correo para crear la contraseña. Pídele que use \"¿Olvidaste tu contraseña?\" en el inicio de sesión."));
                    }).addOnFailureListener(error ->
                            // Sin perfil la cuenta quedaría huérfana: se borra para poder reintentar con el mismo correo.
                            nuevo.delete().addOnCompleteListener(borrado -> {
                                secundaria.signOut();
                                callback.complete(null, borrado.isSuccessful()
                                        ? "No se guardó el perfil del administrador. Revisa tu conexión e inténtalo de nuevo."
                                        : "Se creó la cuenta pero no su perfil. Avisa al equipo antes de reintentar con ese correo.", null);
                            }));
                });
    }

    private static FirebaseApp app(Context context) {
        for (FirebaseApp app : FirebaseApp.getApps(context)) if (APP_NAME.equals(app.getName())) return app;
        FirebaseApp app = FirebaseApp.initializeApp(context, FirebaseApp.getInstance().getOptions(), APP_NAME);
        if (authEmulator != null) {
            String[] host = authEmulator.split(":");
            FirebaseAuth.getInstance(app).useEmulator(host[0], Integer.parseInt(host[1]));
        }
        return app;
    }

    /** Contraseña inicial que nadie ve; el administrador crea la suya desde el correo. */
    private static String claveInicial() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
        SecureRandom random = new SecureRandom();
        StringBuilder clave = new StringBuilder("Ad9");
        for (int i = 0; i < 29; i++) clave.append(chars.charAt(random.nextInt(chars.length())));
        return clave.toString();
    }
}
