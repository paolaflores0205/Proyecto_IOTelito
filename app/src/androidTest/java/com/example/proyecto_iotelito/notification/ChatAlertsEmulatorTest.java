package com.example.proyecto_iotelito.notification;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.service.notification.StatusBarNotification;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.example.proyecto_iotelito.MainActivity;
import com.example.proyecto_iotelito.data.SessionRepository;
import com.example.proyecto_iotelito.model.auth.AuthenticatedUser;
import com.example.proyecto_iotelito.model.auth.UserRole;
import com.example.proyecto_iotelito.ui.hoteladmin.HotelAdminMainActivity;
import com.example.proyecto_iotelito.ui.hoteladmin.mensajes.AdminChatActivity;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Optativa: solo AVD y emuladores locales (Auth 9099, Firestore 8180); nunca toca Firebase real. */
@RunWith(AndroidJUnit4.class)
public class ChatAlertsEmulatorTest {
    private static final String PROJECT = "demo-iotelito-auth";
    private static final String DOCS = "projects/" + PROJECT + "/databases/(default)/documents";
    private static final int HOTEL = 77, RESERVA = 5551234;
    private final Instrumentation ins = InstrumentationRegistry.getInstrumentation();
    private final Context context = ins.getTargetContext();
    private FirebaseOptions original;
    private FirebaseFirestore db;

    private void local(String method, String url, String json) throws Exception {
        HttpURLConnection request = (HttpURLConnection) new URL(url).openConnection();
        request.setRequestMethod(method); request.setConnectTimeout(10000); request.setReadTimeout(10000);
        request.setRequestProperty("Authorization", "Bearer owner");
        if (json != null) {
            request.setRequestProperty("Content-Type", "application/json"); request.setDoOutput(true);
            try (java.io.OutputStream out = request.getOutputStream()) { out.write(json.getBytes(StandardCharsets.UTF_8)); }
        }
        assertEquals("Preparación del emulador local", 200, request.getResponseCode()); request.disconnect();
    }

    private static JSONObject s(String v) throws Exception { return new JSONObject().put("stringValue", v); }
    private static JSONObject i(long v) throws Exception { return new JSONObject().put("integerValue", String.valueOf(v)); }
    private static JSONObject b(boolean v) throws Exception { return new JSONObject().put("booleanValue", v); }

    private void escribir(String path, JSONObject fields) throws Exception {
        JSONObject doc = new JSONObject().put("name", DOCS + "/" + path).put("fields", fields);
        local("POST", "http://127.0.0.1:8180/v1/" + DOCS + ":commit",
                new JSONObject().put("writes", new JSONArray().put(new JSONObject().put("update", doc))).toString());
    }

    private void perfil(String uid, String email, String nombre, String rol, Integer hotelId) throws Exception {
        escribir("users/" + uid, new JSONObject().put("uid", s(uid)).put("name", s(nombre)).put("email", s(email))
                .put("role", s(rol)).put("active", b(true))
                .put("hotelId", hotelId == null ? new JSONObject().put("nullValue", JSONObject.NULL) : i(hotelId)));
    }

    private void mensaje(String senderUid, String senderRole, String texto) throws Exception {
        escribir("reservations/" + RESERVA + "/messages/" + UUID.randomUUID(), new JSONObject()
                .put("senderUid", s(senderUid)).put("senderRole", s(senderRole)).put("text", s(texto))
                .put("createdAt", new JSONObject().put("timestampValue", Instant.now().toString())));
    }

    private StatusBarNotification aviso(String owner, long esperaMs) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        long limite = System.currentTimeMillis() + esperaMs;
        do {
            for (StatusBarNotification n : manager.getActiveNotifications())
                if (("chat-msg:" + owner).equals(n.getTag())) return n;
            android.os.SystemClock.sleep(300);
        } while (System.currentTimeMillis() < limite);
        return null;
    }

    private void captura(String name) throws Exception {
        android.graphics.Bitmap bitmap = ins.getUiAutomation().takeScreenshot();
        assertNotNull(bitmap);
        try (java.io.FileOutputStream stream = new java.io.FileOutputStream(
                new java.io.File(context.getExternalFilesDir(null), name + ".png"))) {
            assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream));
        } finally { bitmap.recycle(); }
    }

    private void verPanel(String name) throws Exception {
        ins.getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS);
        android.os.SystemClock.sleep(1800);
        captura(name);
        ins.getUiAutomation().performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        android.os.SystemClock.sleep(800);
    }

    private Activity entrar(String email, String uid, String nombre, UserRole rol, Integer hotelId, Class<?> pantalla) throws Exception {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        Tasks.await(auth.signInWithEmailAndPassword(email, "Local-test-123"), 20, TimeUnit.SECONDS);
        ins.runOnMainSync(() -> SessionRepository.guardar(context, new AuthenticatedUser(email, nombre, rol, uid, hotelId)));
        Activity activity = ins.startActivitySync(new Intent(context, pantalla).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        android.os.SystemClock.sleep(4000); // primera respuesta del servidor: lo anterior no se avisa
        return activity;
    }

    @After public void cleanup() throws Exception {
        if (original == null) return;
        ins.runOnMainSync(() -> SessionRepository.cerrar(context));
        Tasks.await(db.terminate(), 10, TimeUnit.SECONDS);
        FirebaseApp.getInstance().delete(); FirebaseApp.initializeApp(context, original);
    }

    @Test public void avisaMensajesDelChatHotelEnAmbosSentidos() throws Exception {
        assumeTrue("true".equals(InstrumentationRegistry.getArguments().getString("chatEmulator")));
        ins.getUiAutomation().grantRuntimePermission(context.getPackageName(), android.Manifest.permission.POST_NOTIFICATIONS);
        original = FirebaseApp.getInstance().getOptions(); FirebaseApp.getInstance().delete();
        FirebaseApp.initializeApp(context, new FirebaseOptions.Builder().setApiKey("fake-api-key")
                .setApplicationId("1:123456:android:abcdef").setProjectId(PROJECT).build());
        FirebaseAuth auth = FirebaseAuth.getInstance(); auth.useEmulator("127.0.0.1", 9099);
        db = FirebaseFirestore.getInstance(); db.useEmulator("127.0.0.1", 8180);
        db.setFirestoreSettings(new FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build());
        local("DELETE", "http://127.0.0.1:8180/emulator/v1/projects/" + PROJECT + "/databases/(default)/documents", null);
        local("DELETE", "http://127.0.0.1:9099/emulator/v1/projects/" + PROJECT + "/accounts", null);

        long t = System.currentTimeMillis();
        String adminEmail = "admin-" + t + "@example.test", clientEmail = "cliente-" + t + "@example.test";
        String adminUid = Tasks.await(auth.createUserWithEmailAndPassword(adminEmail, "Local-test-123"), 20, TimeUnit.SECONDS).getUser().getUid();
        String clientUid = Tasks.await(auth.createUserWithEmailAndPassword(clientEmail, "Local-test-123"), 20, TimeUnit.SECONDS).getUser().getUid();
        auth.signOut();
        perfil(adminUid, adminEmail, "Admin Emulador", "HOTEL_ADMIN", HOTEL);
        perfil(clientUid, clientEmail, "Lucía Prueba", "CLIENT", null);
        escribir("hotels/" + HOTEL, new JSONObject().put("id", i(HOTEL)).put("name", s("Hotel Emulador"))
                .put("administratorUid", s(adminUid)).put("active", b(true)));
        escribir("reservations/" + RESERVA, new JSONObject().put("id", i(RESERVA)).put("clientUid", s(clientUid))
                .put("clientName", s("Lucía Prueba")).put("hotelId", i(HOTEL)).put("hotelName", s("Hotel Emulador"))
                .put("estado", s("CONFIRMADA")).put("codigo", s("IOT-77-0001")).put("roomName", s("Suite"))
                .put("fechaEntrada", s("2026-12-13")).put("fechaSalida", s("2026-12-16"))
                .put("precioTotal", new JSONObject().put("doubleValue", 300.0)));
        mensaje(clientUid, "CLIENT", "Mensaje antiguo que no debe avisarse");

        // 1) El administrador recibe el mensaje del huésped aunque esté en otra pantalla.
        Activity admin = entrar(adminEmail, adminUid, "Admin Emulador", UserRole.HOTEL_ADMIN, HOTEL, HotelAdminMainActivity.class);
        assertNull("No debe avisar mensajes anteriores", aviso(adminUid, 500));
        mensaje(clientUid, "CLIENT", "Hola, ¿a qué hora es el desayuno?");
        StatusBarNotification n = aviso(adminUid, 15000);
        assertNotNull("El administrador no recibió el aviso", n);
        assertEquals("Mensaje de Lucía Prueba", n.getNotification().extras.getString(Notification.EXTRA_TITLE));
        assertEquals("Hola, ¿a qué hora es el desayuno?", n.getNotification().extras.getCharSequence(Notification.EXTRA_TEXT).toString());
        verPanel("chat-aviso-1-admin");

        // 2) Con esa conversación abierta no se avisa y se retira el aviso anterior.
        Activity chat = ins.startActivitySync(new Intent(context, AdminChatActivity.class)
                .putExtra(AdminChatActivity.EXTRA_CONVERSACION_ID, RESERVA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        android.os.SystemClock.sleep(1500);
        assertNull("Abrir el chat debe retirar el aviso", aviso(adminUid, 300));
        mensaje(clientUid, "CLIENT", "Ya lo vi en el chat");
        assertNull("No se avisa el chat que está en pantalla", aviso(adminUid, 5000));
        ins.runOnMainSync(() -> { chat.finish(); admin.finish(); SessionRepository.cerrar(context); });
        android.os.SystemClock.sleep(1500);

        // 3) El huésped recibe la respuesta del hotel.
        Activity cliente = entrar(clientEmail, clientUid, "Lucía Prueba", UserRole.CLIENT, null, MainActivity.class);
        mensaje(adminUid, "HOTEL_ADMIN", "El desayuno es de 7 a 10 a. m.");
        n = aviso(clientUid, 15000);
        assertNotNull("El huésped no recibió el aviso", n);
        assertEquals("Mensaje de Hotel Emulador", n.getNotification().extras.getString(Notification.EXTRA_TITLE));
        verPanel("chat-aviso-2-cliente");

        // 4) Al cerrar sesión se retiran los avisos de esa cuenta.
        ins.runOnMainSync(() -> { cliente.finish(); SessionRepository.cerrar(context); });
        android.os.SystemClock.sleep(800);
        assertNull("Los avisos deben retirarse al cerrar sesión", aviso(clientUid, 300));
    }
}
