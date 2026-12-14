package com.example.proyecto_iotelito.ui.hoteladmin.mensajes;

import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.WindowCompat;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.HotelAdminSampleData;
import com.example.proyecto_iotelito.data.hoteladmin.HotelAdminLocalStore;
import com.example.proyecto_iotelito.databinding.ActivityHoteladminChatBinding;
import com.example.proyecto_iotelito.model.Mensaje;
import com.example.proyecto_iotelito.model.hoteladmin.Conversacion;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;

/** Pantalla adm-chat-cliente. Las respuestas se guardan localmente con fecha y hora. */
public class AdminChatActivity extends AppCompatActivity {
    public static final String EXTRA_CONVERSACION_ID = "conversacion_id";

    private ActivityHoteladminChatBinding binding;
    private Conversacion conversacion;
    private ArrayList<Mensaje> mensajes;
    private com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelChat remote;
    private int bookingId;

    @SuppressWarnings("unchecked")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // En edge-to-edge, el padding del IME lo aplica IoTelitoApplication.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityHoteladminChatBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        if (!com.example.proyecto_iotelito.ui.hoteladmin.HotelAdminAccessGuard.allow(this)) return;
        if (com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelAdminRepository.remote(this)) { iniciarRemoto(); return; }
        conversacion = HotelAdminSampleData.conversacion(
                getIntent().getIntExtra(EXTRA_CONVERSACION_ID, 1));
        mensajes = historialInicial();

        binding.ivBack.setOnClickListener(v -> finish());
        binding.tvNombre.setText(conversacion.clienteNombre);
        binding.tvHabitacion.setText(conversacion.habitacion);
        binding.tvInicial.setText(conversacion.inicial);
        binding.tvVerReserva.setOnClickListener(v -> mostrarDetalleReserva());
        binding.btnAdjuntar.setOnClickListener(v -> Toast.makeText(
                this, R.string.hoteladmin_adjuntos_posterior, Toast.LENGTH_SHORT).show());
        binding.btnEnviar.setOnClickListener(v -> enviarMensaje());
        binding.scrollMensajes.addOnLayoutChangeListener((v, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> {
            if (bottom - top < oldBottom - oldTop) {
                binding.scrollMensajes.post(() -> binding.scrollMensajes.fullScroll(View.FOCUS_DOWN));
            }
        });
        binding.etMensaje.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                enviarMensaje();
                return true;
            }
            return false;
        });
        renderMensajes();
        binding.btnEnviar.setEnabled(false);
        HotelAdminLocalStore.get(this).loadMessages(conversacion.id, saved -> {
            if (isFinishing() || isDestroyed()) return;
            mensajes.addAll(saved);
            binding.btnEnviar.setEnabled(true);
            renderMensajes();
        }, error -> {
            if (isFinishing() || isDestroyed()) return;
            Toast.makeText(this, R.string.hoteladmin_error_carga_local, Toast.LENGTH_LONG).show();
        });
    }

    private void iniciarRemoto() {
        bookingId = getIntent().getIntExtra(EXTRA_CONVERSACION_ID, -1);
        if (bookingId <= 0) { finish(); return; }
        remote = new com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelChat(this);
        mensajes = new ArrayList<>();
        binding.ivBack.setOnClickListener(v -> finish());
        binding.tvNombre.setText("Reserva " + bookingId);
        binding.tvHabitacion.setText("Conversación con el huésped");
        binding.tvInicial.setText("H");
        binding.btnAdjuntar.setVisibility(View.GONE);
        binding.tvVerReserva.setOnClickListener(v -> startActivity(new android.content.Intent(this,
                com.example.proyecto_iotelito.ui.hoteladmin.reservas.CobroCheckoutActivity.class)
                .putExtra(com.example.proyecto_iotelito.ui.hoteladmin.reservas.CobroCheckoutActivity.EXTRA_RESERVA_ID, bookingId)));
        binding.btnEnviar.setOnClickListener(v -> enviarMensaje());
        binding.etMensaje.setOnEditorActionListener((v, action, event) -> {
            if (action == EditorInfo.IME_ACTION_SEND) { enviarMensaje(); return true; } return false;
        });
        binding.btnEnviar.setEnabled(false);
        remote.messages(bookingId).observe(this, state -> {
            mensajes.clear();
            for (com.google.firebase.firestore.DocumentSnapshot doc : state.rows)
                mensajes.add(com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelChat.decode(doc));
            renderMensajes();
            binding.btnEnviar.setEnabled(!state.loading && state.error == null);
            if (state.error != null) Toast.makeText(this, state.error, Toast.LENGTH_LONG).show();
        });
    }

    private ArrayList<Mensaje> historialInicial() {
        return new ArrayList<>(HotelAdminSampleData.chatDe(conversacion.id));
    }

    private void enviarMensaje() {
        if (!binding.btnEnviar.isEnabled()) return;
        String texto = String.valueOf(binding.etMensaje.getText()).trim();
        if (TextUtils.isEmpty(texto)) {
            binding.etMensaje.setError(getString(R.string.hoteladmin_escribe_mensaje_error));
            return;
        }
        binding.btnEnviar.setEnabled(false);
        if (remote != null) {
            try {
                remote.send(bookingId, texto).addOnCompleteListener(task -> {
                    if (isFinishing() || isDestroyed()) return;
                    binding.btnEnviar.setEnabled(true);
                    if (task.isSuccessful()) binding.etMensaje.setText("");
                    else Toast.makeText(this, "No se envió el mensaje. Revisa conexión y permisos.", Toast.LENGTH_LONG).show();
                });
            } catch (RuntimeException error) { binding.btnEnviar.setEnabled(true); binding.etMensaje.setError(error.getMessage()); }
            return;
        }
        HotelAdminLocalStore.get(this).saveMessage(conversacion.id, texto, error -> {
            if (isFinishing() || isDestroyed()) return;
            binding.btnEnviar.setEnabled(true);
            if (error != null) {
                Toast.makeText(this, R.string.hoteladmin_error_guardado_local,
                        Toast.LENGTH_LONG).show();
                return;
            }
            mensajes.add(new Mensaje(texto, false, java.text.DateFormat.getDateTimeInstance(
                    java.text.DateFormat.SHORT, java.text.DateFormat.SHORT)
                    .format(new java.util.Date())));
            binding.etMensaje.setText("");
            renderMensajes();
        });
    }

    private void renderMensajes() {
        binding.llMensajes.removeAllViews();
        for (Mensaje mensaje : mensajes) agregarBurbuja(mensaje);
        binding.scrollMensajes.post(() -> binding.scrollMensajes.fullScroll(View.FOCUS_DOWN));
    }

    private void agregarBurbuja(Mensaje mensaje) {
        LinearLayout fila = new LinearLayout(this);
        fila.setGravity(mensaje.deHuesped ? Gravity.START : Gravity.END);
        LinearLayout.LayoutParams filaParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        filaParams.topMargin = dp(8);
        fila.setLayoutParams(filaParams);

        LinearLayout bloque = new LinearLayout(this);
        bloque.setOrientation(LinearLayout.VERTICAL);
        bloque.setGravity(mensaje.deHuesped ? Gravity.START : Gravity.END);

        TextView burbuja = new TextView(this);
        burbuja.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.74f));
        burbuja.setPadding(dp(12), dp(9), dp(12), dp(9));
        burbuja.setText(mensaje.texto);
        burbuja.setTextSize(13.5f);
        burbuja.setBackgroundResource(mensaje.deHuesped
                ? R.drawable.bg_bubble_izquierda : R.drawable.bg_bubble_derecha);
        burbuja.setTextColor(ContextCompat.getColor(this,
                mensaje.deHuesped ? R.color.io_text_primary : R.color.white));

        if (!mensaje.deHuesped) {
            burbuja.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(this, R.color.hoteladmin_accent_text)));
        }

        TextView hora = new TextView(this);
        hora.setText(mensaje.hora);
        hora.setTextColor(ContextCompat.getColor(this, R.color.io_text_secondary));
        hora.setTextSize(10f);
        hora.setTypeface(null, Typeface.NORMAL);
        hora.setPadding(dp(4), dp(2), dp(4), 0);
        bloque.addView(burbuja);
        bloque.addView(hora);
        fila.addView(bloque);
        binding.llMensajes.addView(fila);
    }

    private void mostrarDetalleReserva() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.hoteladmin_detalle_reserva_activa)
                .setMessage(getString(R.string.hoteladmin_detalle_reserva_chat,
                        conversacion.clienteNombre, conversacion.habitacion))
                .setPositiveButton(R.string.hoteladmin_entendido, null)
                .show();
    }

    private String chatClave() {
        return com.example.proyecto_iotelito.notification.ChatAlerts.hotel(getIntent().getIntExtra(EXTRA_CONVERSACION_ID, -1));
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
