package com.example.proyecto_iotelito.ui.reservas;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.SampleData;
import com.example.proyecto_iotelito.model.Hotel;
import com.example.proyecto_iotelito.model.Mensaje;

import java.util.List;

/**
 * Chat estático con el hotel (sin backend). Los mensajes que el huésped
 * envía se agregan localmente y reciben una respuesta automática tras un
 * breve retraso, para simular una conversación real (Clase 3.2 - UI).
 */
public class ChatHotelActivity extends AppCompatActivity {

    public static final String EXTRA_RESERVA_ID = "extra_reserva_id";
    public static final String EXTRA_HOTEL_ID = "extra_hotel_id";
    public static final String EXTRA_CONVERSACION_ID = "extra_conversacion_id";

    private com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelChat remote;
    private int bookingId;
    private boolean reservaActiva = true;
    private boolean chatCargando = false;
    private boolean chatConError = false;
    private LinearLayout mensajesContainer;
    private ScrollView scrollMensajes;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat_hotel);

        int hotelId = getIntent().getIntExtra(EXTRA_HOTEL_ID, 1);
        int conversacionId = getIntent().getIntExtra(EXTRA_CONVERSACION_ID, 0);
        com.example.proyecto_iotelito.data.ClientDataLoader.hotel(this, hotelId, hotel -> {

        findViewById(R.id.iv_back).setOnClickListener(v -> finish());
        ((TextView) findViewById(R.id.tv_hotel_nombre)).setText(hotel.name);
        ((TextView) findViewById(R.id.tv_avatar_inicial)).setText(hotel.name.substring(0, 1));

        mensajesContainer = findViewById(R.id.mensajes_container);
        scrollMensajes = findViewById(R.id.scroll_mensajes);
        scrollMensajes.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top < oldBottom - oldTop) {
                scrollMensajes.post(() -> scrollMensajes.fullScroll(View.FOCUS_DOWN));
            }
        });

        boolean online = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser() != null;
        List<Mensaje> historial = online ? java.util.Collections.emptyList() : SampleData.chatDeConversacion(conversacionId, hotel.name);
        if (online) {
            bookingId = getIntent().getIntExtra(EXTRA_RESERVA_ID, -1);
            if (bookingId <= 0) { android.widget.Toast.makeText(this, "Abre el chat desde una reserva.", android.widget.Toast.LENGTH_LONG).show(); finish(); return; }
            remote = new com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelChat(this);
            chatCargando = true;
            actualizarEstadoEnvio();
            com.example.proyecto_iotelito.data.ReservaRepository.getInstance(this).observarTodas()
                    .observe(this, rows -> {
                        for (com.example.proyecto_iotelito.model.Reserva row : rows) {
                            if (row.id == bookingId) {
                                reservaActiva = row.esActiva();
                                actualizarEstadoEnvio();
                                break;
                            }
                        }
                    });
            remote.messages(bookingId).observe(this, state -> {
                mensajesContainer.removeAllViews();
                for (com.google.firebase.firestore.DocumentSnapshot doc : state.rows)
                    agregarBurbuja(com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelChat.decode(doc));
                scrollAlFinal();
                chatCargando = state.loading;
                chatConError = state.error != null;
                actualizarEstadoEnvio();
                if (state.error != null) android.widget.Toast.makeText(this, state.error, android.widget.Toast.LENGTH_LONG).show();
            });
        }
        for (Mensaje mensaje : historial) {
            agregarBurbuja(mensaje);
        }
        scrollAlFinal();

        EditText etMensaje = findViewById(R.id.et_mensaje);
        etMensaje.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                enviarMensaje(etMensaje);
                return true;
            }
            return false;
        });
        findViewById(R.id.btn_enviar).setOnClickListener(v -> enviarMensaje(etMensaje));
        });
    }

    private void actualizarEstadoEnvio() {
        boolean habilitado = reservaActiva && !chatCargando && !chatConError;
        EditText etMensaje = findViewById(R.id.et_mensaje);
        View btnEnviar = findViewById(R.id.btn_enviar);
        TextView tvEstado = findViewById(R.id.tv_chat_estado);
        if (etMensaje != null) {
            etMensaje.setEnabled(reservaActiva);
            etMensaje.setHint(reservaActiva ? R.string.hint_mensaje : R.string.chat_hotel_solo_lectura);
        }
        if (btnEnviar != null) {
            btnEnviar.setEnabled(habilitado);
            btnEnviar.setAlpha(habilitado ? 1f : 0.4f);
        }
        if (tvEstado != null) {
            tvEstado.setText(reservaActiva ? R.string.estado_en_linea : R.string.chat_hotel_solo_lectura);
            tvEstado.setTextColor(ContextCompat.getColor(this,
                    reservaActiva ? R.color.io_teal : R.color.io_text_muted));
        }
    }

    private void enviarMensaje(EditText etMensaje) {
        if (!reservaActiva) {
            android.widget.Toast.makeText(this, R.string.chat_hotel_solo_lectura, android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        String texto = etMensaje.getText().toString().trim();
        if (TextUtils.isEmpty(texto)) {
            return;
        }
        if (remote != null) {
            if (!findViewById(R.id.btn_enviar).isEnabled()) return;
            findViewById(R.id.btn_enviar).setEnabled(false);
            try {
                remote.send(bookingId, texto).addOnCompleteListener(task -> {
                    if (isFinishing() || isDestroyed()) return;
                    actualizarEstadoEnvio();
                    if (task.isSuccessful()) etMensaje.setText("");
                    else android.widget.Toast.makeText(this, "No se envió el mensaje. Revisa conexión y permisos.", android.widget.Toast.LENGTH_LONG).show();
                });
            } catch (RuntimeException error) { actualizarEstadoEnvio(); etMensaje.setError(error.getMessage()); }
            return;
        }
        agregarBurbuja(new Mensaje(texto, true, "ahora"));
        etMensaje.setText("");
        scrollAlFinal();

        handler.postDelayed(() -> {
            agregarBurbuja(new Mensaje(getString(R.string.respuesta_automatica), false, "ahora"));
            scrollAlFinal();
        }, 1200);
    }

    private void agregarBurbuja(Mensaje mensaje) {
        LinearLayout fila = new LinearLayout(this);
        fila.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams filaParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        filaParams.topMargin = dp(8);
        fila.setLayoutParams(filaParams);
        fila.setGravity(mensaje.deHuesped ? Gravity.END : Gravity.START);

        LinearLayout bloque = new LinearLayout(this);
        bloque.setOrientation(LinearLayout.VERTICAL);
        bloque.setGravity(mensaje.deHuesped ? Gravity.END : Gravity.START);

        TextView burbuja = new TextView(this);
        burbuja.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        burbuja.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.72f));
        burbuja.setPadding(dp(12), dp(8), dp(12), dp(8));
        burbuja.setText(mensaje.texto);
        burbuja.setTextSize(13.5f);
        burbuja.setBackgroundResource(mensaje.deHuesped ? R.drawable.bg_bubble_derecha : R.drawable.bg_bubble_izquierda);
        burbuja.setTextColor(ContextCompat.getColor(this,
                mensaje.deHuesped ? R.color.white : R.color.io_text_primary));
        bloque.addView(burbuja);

        if (mensaje.hora != null && !mensaje.hora.trim().isEmpty()) {
            TextView hora = new TextView(this);
            hora.setText(mensaje.hora);
            hora.setTextColor(ContextCompat.getColor(this, R.color.io_text_muted));
            hora.setTextSize(10f);
            hora.setPadding(dp(4), dp(2), dp(4), 0);
            bloque.addView(hora);
        }

        fila.addView(bloque);
        mensajesContainer.addView(fila);
    }

    private void scrollAlFinal() {
        scrollMensajes.post(() -> scrollMensajes.fullScroll(View.FOCUS_DOWN));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }

    private String chatClave() {
        return com.example.proyecto_iotelito.notification.ChatAlerts.hotel(getIntent().getIntExtra(EXTRA_RESERVA_ID, -1));
    }

    @Override
    protected void onResume() {
        super.onResume();
        com.example.proyecto_iotelito.notification.ChatAlerts.abrir(this, chatClave());
    }

    @Override
    protected void onPause() {
        com.example.proyecto_iotelito.notification.ChatAlerts.cerrar(chatClave());
        super.onPause();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
