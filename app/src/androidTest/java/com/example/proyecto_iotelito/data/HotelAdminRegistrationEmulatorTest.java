package com.example.proyecto_iotelito.data;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.proyecto_iotelito.data.superadmin.FirebaseHotelAdminRegistrar;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;
import com.google.firebase.firestore.QuerySnapshot;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

/** Optativa: solo AVD y emuladores locales (Auth 9099, Firestore 8180); nunca toca Firebase real. */
@RunWith(AndroidJUnit4.class)
public class HotelAdminRegistrationEmulatorTest {
    private static final String PROJECT = "demo-iotelito-auth";
    private final android.app.Instrumentation ins = InstrumentationRegistry.getInstrumentation();
    private final Context context = ins.getTargetContext();
    private FirebaseOptions original;
    private FirebaseFirestore db;

    private void localRequest(String method, String url, String json) throws Exception {
        HttpURLConnection request = (HttpURLConnection) new URL(url).openConnection();
        request.setRequestMethod(method); request.setConnectTimeout(10000); request.setReadTimeout(10000);
        request.setRequestProperty("Authorization", "Bearer owner");
        if (json != null) {
            request.setRequestProperty("Content-Type", "application/json"); request.setDoOutput(true);
            try (java.io.OutputStream out = request.getOutputStream()) { out.write(json.getBytes(StandardCharsets.UTF_8)); }
        }
        assertEquals("Preparación del emulador local", 200, request.getResponseCode()); request.disconnect();
    }

    private void seedSuperadmin(String uid, String email) throws Exception {
        JSONObject fields = new JSONObject()
                .put("uid", new JSONObject().put("stringValue", uid))
                .put("name", new JSONObject().put("stringValue", "Superadmin local"))
                .put("email", new JSONObject().put("stringValue", email))
                .put("role", new JSONObject().put("stringValue", "SUPERADMIN"))
                .put("active", new JSONObject().put("booleanValue", true));
        JSONObject doc = new JSONObject().put("name", "projects/" + PROJECT + "/databases/(default)/documents/users/" + uid)
                .put("fields", fields);
        localRequest("POST", "http://127.0.0.1:8180/v1/projects/" + PROJECT + "/databases/(default)/documents:commit",
                new JSONObject().put("writes", new JSONArray().put(new JSONObject().put("update", doc))).toString());
    }

    private String[] registrar(String correo) throws Exception {
        String[] out = new String[3];
        CountDownLatch done = new CountDownLatch(1);
        ins.runOnMainSync(() -> FirebaseHotelAdminRegistrar.registrar(context, "Rosa María", "Quispe Ñahui", "DNI",
                "45678912", "987654321", correo, (uid, error, aviso) -> {
                    out[0] = uid; out[1] = error; out[2] = aviso; done.countDown();
                }));
        assertTrue("El registro no terminó", done.await(40, TimeUnit.SECONDS));
        return out;
    }

    private boolean denegado(String uid, Map<String, Object> data) {
        try { Tasks.await(db.collection("users").document(uid).set(data), 15, TimeUnit.SECONDS); return false; }
        catch (Exception expected) { return true; }
    }

    private Map<String, Object> perfil(String uid, String role, Object hotelId, String actor) {
        Map<String, Object> p = new HashMap<>();
        p.put("uid", uid); p.put("name", "Ana Ríos"); p.put("firstNames", "Ana"); p.put("lastNames", "Ríos");
        p.put("email", "ana@hotel.pe"); p.put("documentType", "DNI"); p.put("documentNumber", "12345678");
        p.put("phone", "912345678"); p.put("role", role); p.put("active", true); p.put("hotelId", hotelId);
        p.put("createdAt", FieldValue.serverTimestamp()); p.put("updatedAt", FieldValue.serverTimestamp());
        p.put("updatedByUid", actor);
        return p;
    }

    private void captura(String name) throws Exception {
        ins.waitForIdleSync(); android.os.SystemClock.sleep(1500);
        android.graphics.Bitmap bitmap = ins.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(
                new java.io.File(context.getExternalFilesDir(null), name + ".png"))) {
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream));
        } finally { bitmap.recycle(); }
    }

    private void capturasDeLaPantalla(String superUid, String superEmail) throws Exception {
        ins.runOnMainSync(() -> SessionRepository.guardar(context, new com.example.proyecto_iotelito.model.auth.AuthenticatedUser(
                superEmail, "Superadmin local", com.example.proyecto_iotelito.model.auth.UserRole.SUPERADMIN, superUid)));
        android.app.Activity main = ins.startActivitySync(new android.content.Intent(context,
                com.example.proyecto_iotelito.ui.superadmin.SuperadminMainActivity.class)
                .putExtra(com.example.proyecto_iotelito.ui.superadmin.SuperadminMainActivity.EXTRA_OPEN_TAB,
                        com.example.proyecto_iotelito.R.id.nav_superadmin_users)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
        captura("alta-admin-1-usuarios");
        ins.runOnMainSync(() -> main.findViewById(com.example.proyecto_iotelito.R.id.btn_registrar_admin).performClick());
        android.os.SystemClock.sleep(1500);
        captura("alta-admin-2-formulario");
        android.app.Activity[] form = new android.app.Activity[1];
        ins.runOnMainSync(() -> {
            for (android.app.Activity a : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                    .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) form[0] = a;
        });
        assertTrue(form[0] instanceof com.example.proyecto_iotelito.ui.superadmin.usuarios.RegistrarAdministradorActivity);
        android.app.Activity f = form[0];
        ins.runOnMainSync(() -> {
            ((android.widget.TextView) f.findViewById(com.example.proyecto_iotelito.R.id.et_nombres)).setText("J");
            ((android.widget.TextView) f.findViewById(com.example.proyecto_iotelito.R.id.et_documento)).setText("123");
            ((android.widget.TextView) f.findViewById(com.example.proyecto_iotelito.R.id.et_correo)).setText("correo-sin-arroba");
            f.findViewById(com.example.proyecto_iotelito.R.id.btn_registrar_admin).performClick();
        });
        captura("alta-admin-3-errores");
        ins.runOnMainSync(() -> { f.finish(); main.finish(); SessionRepository.cerrar(context); });
    }

    @After public void cleanup() throws Exception {
        FirebaseHotelAdminRegistrar.authEmulator = null;
        if (original == null) return;
        for (FirebaseApp app : FirebaseApp.getApps(context))
            if (!FirebaseApp.DEFAULT_APP_NAME.equals(app.getName())) app.delete();
        Tasks.await(db.terminate(), 10, TimeUnit.SECONDS);
        FirebaseApp.getInstance().delete(); FirebaseApp.initializeApp(context, original);
    }

    @Test public void superadminRegistraAdministradorSinPerderSuSesion() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("superadminEmulator")));
        for (FirebaseApp app : FirebaseApp.getApps(context))
            if (!FirebaseApp.DEFAULT_APP_NAME.equals(app.getName())) app.delete();
        original = FirebaseApp.getInstance().getOptions(); FirebaseApp.getInstance().delete();
        FirebaseApp.initializeApp(context, new FirebaseOptions.Builder().setApiKey("fake-api-key")
                .setApplicationId("1:123456:android:abcdef").setProjectId(PROJECT).build());
        FirebaseAuth auth = FirebaseAuth.getInstance(); auth.useEmulator("127.0.0.1", 9099);
        db = FirebaseFirestore.getInstance(); db.useEmulator("127.0.0.1", 8180);
        db.setFirestoreSettings(new FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build());
        FirebaseHotelAdminRegistrar.authEmulator = "127.0.0.1:9099";
        localRequest("DELETE", "http://127.0.0.1:8180/emulator/v1/projects/" + PROJECT + "/databases/(default)/documents", null);
        localRequest("DELETE", "http://127.0.0.1:9099/emulator/v1/projects/" + PROJECT + "/accounts", null);

        String superEmail = "superadmin-" + System.currentTimeMillis() + "@example.test";
        String superUid = Tasks.await(auth.createUserWithEmailAndPassword(superEmail, "Local-test-123"),
                20, TimeUnit.SECONDS).getUser().getUid();
        seedSuperadmin(superUid, superEmail);

        String[] r = registrar("  Rosa.Admin@Example.TEST ");
        assertNull("Error al registrar: " + r[1], r[1]);
        assertNull("Aviso de correo: " + r[2], r[2]);
        assertNotNull(r[0]);
        assertEquals("El superadmin debe seguir con su sesión", superUid, auth.getCurrentUser().getUid());

        DocumentSnapshot doc = Tasks.await(db.collection("users").document(r[0]).get(), 15, TimeUnit.SECONDS);
        assertEquals("HOTEL_ADMIN", doc.getString("role"));
        assertEquals("rosa.admin@example.test", doc.getString("email"));
        assertEquals("Rosa María Quispe Ñahui", doc.getString("name"));
        assertEquals(Boolean.TRUE, doc.getBoolean("active"));
        assertNull(doc.get("hotelId"));
        assertNull(doc.get("password"));
        QuerySnapshot logs = Tasks.await(db.collection("logs").whereEqualTo("entityId", r[0]).get(), 15, TimeUnit.SECONDS);
        assertEquals(1, logs.size());
        assertEquals("USER_CREATED", logs.getDocuments().get(0).getString("action"));

        String[] repetido = registrar("rosa.admin@example.test");
        assertEquals("Ya existe una cuenta con ese correo.", repetido[1]);

        // Las reglas no dejan crear otros roles ni administradores con hotel, ni registrarse a sí mismo.
        assertTrue(denegado("otroUid", perfil("otroUid", "SUPERADMIN", null, superUid)));
        assertTrue(denegado("otroUid", perfil("otroUid", "HOTEL_ADMIN", 1, superUid)));
        assertTrue(denegado(superUid + "x", perfil(superUid, "HOTEL_ADMIN", null, superUid)));
        assertFalse(denegado("adminValido", perfil("adminValido", "HOTEL_ADMIN", null, superUid)));

        capturasDeLaPantalla(superUid, superEmail);

        // Un cliente no puede crearse como administrador.
        auth.signOut();
        String clientUid = Tasks.await(auth.createUserWithEmailAndPassword("cliente-" + System.currentTimeMillis()
                + "@example.test", "Local-test-123"), 20, TimeUnit.SECONDS).getUser().getUid();
        assertTrue(denegado(clientUid, perfil(clientUid, "HOTEL_ADMIN", null, clientUid)));
        auth.signOut();
    }
}
