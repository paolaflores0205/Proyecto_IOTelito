package com.example.proyecto_iotelito.notification;

import android.Manifest;
import android.app.Activity;
import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.SessionRepository;
import com.example.proyecto_iotelito.data.TaxiRepository;
import com.example.proyecto_iotelito.data.taxiapi.TaxiApi;
import com.example.proyecto_iotelito.data.taxiapi.TaxiApiException;
import com.example.proyecto_iotelito.data.taxiapi.TaxiApis;
import com.example.proyecto_iotelito.model.auth.AuthenticatedUser;
import com.example.proyecto_iotelito.model.auth.UserRole;
import com.example.proyecto_iotelito.ui.hoteladmin.mensajes.AdminChatActivity;
import com.example.proyecto_iotelito.ui.reservas.ChatHotelActivity;
import com.example.proyecto_iotelito.ui.taxista.ChatPasajeroTaxistaActivity;
import com.example.proyecto_iotelito.ui.taxista.TaxistaNotificaciones;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Avisos de mensajes nuevos en los chats cliente-hotel (Firestore) y pasajero-taxista (API de
 * taxis), en ambos sentidos. Funciona mientras la app está abierta o pasó hace poco a segundo
 * plano; el servidor no emite push de chat. No avisa la conversación que ya está en pantalla.
 */
public final class ChatAlerts implements Application.ActivityLifecycleCallbacks {
    public static final String CHANNEL = "chat_mensajes";
    private static final String TAG = "chat-msg:";
    private static final List<String> CON_CHAT = Arrays.asList("CONFIRMADA", "ACTIVA", "EN_CHECKOUT");
    private static final long SONDEO_MS = 5000, GRACIA_MS = 3 * 60_000, SIN_TAXI_MS = 15_000, SIN_CHAT_MS = 30_000;
    private static final int MAX_TAXIS = 8;

    private static ChatAlerts instance;
    private static volatile String abierto;

    private final Application app;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    // Hilo principal: listeners de Firestore.
    private final Map<Integer, ListenerRegistration> chats = new HashMap<>();
    private final Map<Integer, String> nombres = new HashMap<>();
    private final Map<Integer, Integer> hoteles = new HashMap<>();
    private final Set<Integer> taxis = new HashSet<>();
    // Hilo io: sondeo de la API de taxis.
    private final Map<Long, Long> taxiVisto = new HashMap<>();
    private final Map<Long, Long> sinTaxi = new HashMap<>();
    private ListenerRegistration reservas;
    private volatile String uid;
    private volatile UserRole role;
    private volatile int generation;
    private volatile int iniciadas;
    private volatile long segundoPlanoDesde;
    private boolean sondeando;

    private ChatAlerts(Application app) {
        this.app = app;
    }

    public static void install(Application app) {
        if (instance != null) return;
        instance = new ChatAlerts(app);
        app.registerActivityLifecycleCallbacks(instance);
    }

    public static String hotel(int reserva) {
        return "hotel:" + reserva;
    }

    public static String taxi(long servicio) {
        return "taxi:" + servicio;
    }

    /** La pantalla de chat visible no genera avisos y retira el que ya estaba publicado. */
    public static void abrir(Context context, String clave) {
        abierto = clave;
        String owner = instance == null ? null : instance.uid;
        if (owner != null) NotificationManagerCompat.from(context).cancel(TAG + owner, clave.hashCode());
    }

    public static void cerrar(String clave) {
        if (clave.equals(abierto)) abierto = null;
    }

    public static void cerrarSesion(Context context) {
        if (instance != null) {
            instance.generation++;
            instance.main.post(instance::detener);
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        for (StatusBarNotification notice : manager.getActiveNotifications()) {
            if (notice.getTag() != null && notice.getTag().startsWith(TAG)) manager.cancel(notice.getTag(), notice.getId());
        }
    }

    @Override public void onActivityStarted(@NonNull Activity activity) {
        iniciadas++;
        asegurar();
    }

    @Override public void onActivityStopped(@NonNull Activity activity) {
        iniciadas = Math.max(0, iniciadas - 1);
        if (iniciadas == 0) segundoPlanoDesde = SystemClock.elapsedRealtime();
    }

    @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle state) { }
    @Override public void onActivityResumed(@NonNull Activity activity) { }
    @Override public void onActivityPaused(@NonNull Activity activity) { }
    @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) { }
    @Override public void onActivityDestroyed(@NonNull Activity activity) { }

    private void asegurar() {
        AuthenticatedUser user = SessionRepository.obtener(app);
        FirebaseUser firebase = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || firebase == null || user.getRole() == null || !firebase.getUid().equals(user.getUid())) {
            detener();
            return;
        }
        if (!user.getUid().equals(uid) || user.getRole() != role) {
            detener();
            uid = user.getUid();
            role = user.getRole();
            int gen = ++generation;
            Query query = null;
            if (role == UserRole.CLIENT) {
                query = db().collection("reservations").whereEqualTo("clientUid", uid);
            } else if (role == UserRole.HOTEL_ADMIN && user.getHotelId() != null) {
                query = db().collection("reservations").whereEqualTo("hotelId", user.getHotelId());
            }
            if (query != null) {
                reservas = query.addSnapshotListener((snapshot, error) -> {
                    if (gen == generation && snapshot != null) actualizar(snapshot, gen);
                });
            }
        }
        if ((role == UserRole.CLIENT || role == UserRole.TAXISTA) && !sondeando && !TaxiApis.fake()) {
            sondeando = true;
            main.postDelayed(new Sondeo(generation), 1500);
        }
    }

    private void detener() {
        generation++;
        if (reservas != null) reservas.remove();
        reservas = null;
        for (ListenerRegistration chat : chats.values()) chat.remove();
        chats.clear();
        nombres.clear();
        hoteles.clear();
        synchronized (taxis) {
            taxis.clear();
        }
        io.execute(() -> {
            taxiVisto.clear();
            sinTaxi.clear();
        });
        uid = null;
        role = null;
        sondeando = false;
    }

    private void actualizar(QuerySnapshot snapshot, int gen) {
        Set<Integer> conChat = new HashSet<>();
        Map<Integer, String> candidatos = new HashMap<>();
        boolean cliente = role == UserRole.CLIENT;
        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            try {
                int id = Integer.parseInt(doc.getId());
                String estado = doc.getString("estado");
                if (CON_CHAT.contains(estado)) {
                    conChat.add(id);
                    String nombre = cliente ? doc.getString("hotelName") : doc.getString("clientName");
                    nombres.put(id, nombre == null || nombre.trim().isEmpty() ? (cliente ? "tu hotel" : "un huésped") : nombre.trim());
                    Long hotelId = doc.getLong("hotelId");
                    if (hotelId != null) hoteles.put(id, hotelId.intValue());
                }
                // El taxi usa el id de la reserva y puede pedirse incluso tras el checkout.
                if (cliente && !"CANCELADA".equals(estado) && !"PENDIENTE_PAGO".equals(estado)) {
                    String salida = doc.getString("fechaSalida");
                    candidatos.put(id, salida == null ? "" : salida);
                }
            } catch (RuntimeException ignored) {
                // Un documento incompleto no debe detener los avisos de las demás reservas.
            }
        }
        Iterator<Map.Entry<Integer, ListenerRegistration>> it = chats.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, ListenerRegistration> entry = it.next();
            if (!conChat.contains(entry.getKey())) {
                entry.getValue().remove();
                it.remove();
            }
        }
        for (int id : conChat) if (!chats.containsKey(id)) chats.put(id, escuchar(id, gen));
        List<Map.Entry<Integer, String>> recientes = new ArrayList<>(candidatos.entrySet());
        recientes.sort((a, b) -> b.getValue().compareTo(a.getValue()));
        synchronized (taxis) {
            taxis.clear();
            for (int k = 0; k < recientes.size() && k < MAX_TAXIS; k++) taxis.add(recientes.get(k).getKey());
        }
    }

    private ListenerRegistration escuchar(int reserva, int gen) {
        Set<String> vistos = new HashSet<>();
        boolean[] base = {false};
        return db().collection("reservations").document(String.valueOf(reserva)).collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING).limit(10)
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (gen != generation || snapshot == null) return;
                    boolean avisar = base[0];
                    for (DocumentSnapshot message : snapshot.getDocuments()) {
                        if (!vistos.add(message.getId()) || !avisar) continue;
                        String texto = message.getString("text");
                        String owner = uid;
                        if (owner != null && !owner.equals(message.getString("senderUid"))
                                && message.getTimestamp("createdAt") != null
                                && texto != null && !texto.trim().isEmpty()) {
                            avisarHotel(reserva, texto.trim(), gen);
                        }
                    }
                    // Lo que ya existía al abrir la app (caché o primera respuesta) no se avisa.
                    if (!snapshot.getMetadata().isFromCache()) base[0] = true;
                });
    }

    private void avisarHotel(int reserva, String texto, int gen) {
        if (hotel(reserva).equals(abierto)) return;
        String nombre = nombres.containsKey(reserva) ? nombres.get(reserva) : "";
        Intent intent;
        String titulo;
        if (role == UserRole.CLIENT) {
            Integer hotelId = hoteles.get(reserva);
            if (hotelId == null) return;
            intent = new Intent(app, ChatHotelActivity.class)
                    .putExtra(ChatHotelActivity.EXTRA_RESERVA_ID, reserva)
                    .putExtra(ChatHotelActivity.EXTRA_HOTEL_ID, hotelId.intValue());
            titulo = "Mensaje de " + nombre;
        } else {
            intent = new Intent(app, AdminChatActivity.class)
                    .putExtra(AdminChatActivity.EXTRA_CONVERSACION_ID, reserva);
            titulo = "Mensaje de " + nombre;
        }
        publicar(hotel(reserva), titulo, texto, intent, gen);
    }

    private final class Sondeo implements Runnable {
        private final int gen;

        Sondeo(int gen) {
            this.gen = gen;
        }

        @Override public void run() {
            if (gen != generation) return;
            if (iniciadas == 0 && SystemClock.elapsedRealtime() - segundoPlanoDesde > GRACIA_MS) {
                sondeando = false;
                return;
            }
            UserRole actual = role;
            io.execute(() -> {
                try {
                    if (actual == UserRole.TAXISTA) sondearTaxista(gen);
                    else if (actual == UserRole.CLIENT) sondearCliente(gen);
                } catch (RuntimeException ignored) {
                    // Sin red o API caída: se reintenta en el siguiente ciclo.
                }
                main.postDelayed(this, SONDEO_MS);
            });
        }
    }

    private void sondearCliente(int gen) {
        List<Integer> ids;
        synchronized (taxis) {
            ids = new ArrayList<>(taxis);
        }
        if (ids.isEmpty()) return;
        TaxiApi api = TaxiApis.get(app);
        for (int id : ids) {
            long ahora = SystemClock.elapsedRealtime();
            Long espera = sinTaxi.get((long) id);
            if (espera != null && espera > ahora) continue;
            JSONObject chat;
            try {
                chat = api.mensajes(id);
            } catch (TaxiApiException error) {
                // Reserva sin taxi: se vuelve a consultar en unos segundos, no en cada ciclo.
                if (error.status >= 400 && error.status < 500) sinTaxi.put((long) id, ahora + SIN_TAXI_MS);
                continue;
            }
            if (chat != null && !chat.optBoolean("permiteEnviar")) sinTaxi.put((long) id, ahora + SIN_CHAT_MS);
            revisar(id, chat, gen, null);
        }
    }

    private void sondearTaxista(int gen) {
        TaxiApi api = TaxiApis.get(app);
        JSONObject servicio = api.miServicioActivo();
        if (servicio == null) return;
        long id = servicio.optLong("id", 0);
        if (id <= 0 || id > Integer.MAX_VALUE) return;
        String pasajero = servicio.optString("clienteNombre", "").trim();
        revisar(id, api.mensajes(id), gen, pasajero.isEmpty() ? "Pasajero" : pasajero);
    }

    private void revisar(long id, JSONObject chat, int gen, @Nullable String pasajero) {
        JSONArray mensajes = chat == null ? null : chat.optJSONArray("mensajes");
        if (mensajes == null || gen != generation) return;
        // El taxista comparte la marca de leído con el aviso de su pantalla de viaje.
        boolean taxista = pasajero != null;
        SharedPreferences leidos = app.getSharedPreferences(taxista ? "taxista_chat_leido" : "cliente_chat_taxi_leido", Context.MODE_PRIVATE);
        String clave = taxista ? "srv_" + id : uid + "_" + id;
        Long visto = taxiVisto.get(id);
        if (visto == null && leidos.contains(clave)) visto = leidos.getLong(clave, -1L);
        long max = visto == null ? -1L : visto, ultimoId = -1L;
        String ultimo = null;
        for (int i = 0; i < mensajes.length(); i++) {
            JSONObject m = mensajes.optJSONObject(i);
            if (m == null) continue;
            long mid = m.optLong("id", 0L);
            if (mid > max) max = mid;
            String texto = m.optString("texto", "").trim();
            if (visto != null && mid > visto && mid > ultimoId && !m.optBoolean("mio") && !texto.isEmpty()) {
                ultimoId = mid;
                ultimo = texto;
            }
        }
        taxiVisto.put(id, max);
        if (!leidos.contains(clave) || max > leidos.getLong(clave, -1L)) leidos.edit().putLong(clave, max).apply();
        if (ultimo == null || taxi(id).equals(abierto)) return;
        if (taxista) {
            if (sesionVigente(gen)) TaxistaNotificaciones.notificarMensaje(app, (int) id, pasajero, iniciales(pasajero), ultimo);
        } else {
            Intent intent = ChatPasajeroTaxistaActivity.createIntent(app, "Tu taxista", null)
                    .putExtra(TaxiRepository.EXTRA_ID, (int) id);
            publicar(taxi(id), "Mensaje de tu taxista", ultimo, intent, gen);
        }
    }

    private boolean sesionVigente(int gen) {
        String owner = uid;
        FirebaseUser firebase = FirebaseAuth.getInstance().getCurrentUser();
        return gen == generation && owner != null && firebase != null && owner.equals(firebase.getUid());
    }

    private void publicar(String clave, String titulo, String texto, Intent intent, int gen) {
        String owner = uid;
        if (!sesionVigente(gen) || !permiso()) return;
        canal(app);
        if (texto.length() > 300) texto = texto.substring(0, 300) + "…";
        int id = clave.hashCode();
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent link = PendingIntent.getActivity(app, id, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            NotificationManagerCompat.from(app).notify(TAG + owner, id, new NotificationCompat.Builder(app, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notifications)
                    .setContentTitle(titulo)
                    .setContentText(texto)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(texto))
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setPublicVersion(new NotificationCompat.Builder(app, CHANNEL)
                            .setSmallIcon(R.drawable.ic_notifications)
                            .setContentTitle("Nuevo mensaje en IoTelito").build())
                    .setContentIntent(link)
                    .setAutoCancel(true)
                    .build());
        } catch (SecurityException ignored) {
            // El usuario retiró el permiso de notificaciones.
        }
    }

    private boolean permiso() {
        return (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) && NotificationManagerCompat.from(app).areNotificationsEnabled();
    }

    public static void canal(Context context) {
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Mensajes del chat", NotificationManager.IMPORTANCE_HIGH);
        channel.setDescription("Mensajes nuevos del hotel, del huésped o del taxista");
        context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    static String iniciales(String nombre) {
        StringBuilder result = new StringBuilder();
        for (String parte : nombre.trim().split("\\s+")) {
            if (!parte.isEmpty() && result.length() < 2) result.append(parte.charAt(0));
        }
        return result.length() == 0 ? "P" : result.toString().toUpperCase(Locale.ROOT);
    }

    private static FirebaseFirestore db() {
        return FirebaseFirestore.getInstance();
    }
}
