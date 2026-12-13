package com.example.proyecto_iotelito.ui.hoteladmin.hotel;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.data.HotelAdminSampleData;
import com.example.proyecto_iotelito.data.SessionRepository;
import com.example.proyecto_iotelito.data.hoteladmin.FirebaseHotelAdminRepository;
import com.example.proyecto_iotelito.data.superadmin.SuperadminRepository;
import com.example.proyecto_iotelito.databinding.ActivityHoteladminPerfilBinding;
import com.example.proyecto_iotelito.model.auth.AuthenticatedUser;
import com.example.proyecto_iotelito.ui.auth.LoginActivity;
import com.example.proyecto_iotelito.ui.hoteladmin.HotelAdminAccessGuard;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.Locale;

/** Perfil de consulta; utiliza la misma sesión y hotel asignado del panel admin. */
public class PerfilHotelAdminActivity extends AppCompatActivity {
    private ActivityHoteladminPerfilBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (!HotelAdminAccessGuard.allow(this)) return;
        AuthenticatedUser account = SessionRepository.obtener(this);
        if (account == null) { finish(); return; }

        binding = ActivityHoteladminPerfilBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbar.tvTitle.setText(R.string.hoteladmin_perfil_titulo);
        binding.toolbar.ivBack.setOnClickListener(v -> finish());
        binding.tvNombre.setText(valueOrUnavailable(account.getDisplayName()));
        binding.tvCorreo.setText(valueOrUnavailable(account.getEmail()));
        binding.tvIniciales.setText(initials(account.getDisplayName()));
        binding.btnLogout.setOnClickListener(v -> confirmarSalida());

        if (FirebaseHotelAdminRepository.remote(this)) {
            new FirebaseHotelAdminRepository(this).observeHotel().observe(this, state -> {
                if (state.loading) binding.tvHotel.setText(R.string.hoteladmin_cargando_remoto);
                else binding.tvHotel.setText(valueOrUnavailable(state.data != null ? state.data.name : null));
            });
        } else {
            SuperadminRepository.getInstance(this).hotel(HotelAdminSampleData.HOTEL_ID)
                    .observe(this, hotel -> binding.tvHotel.setText(valueOrUnavailable(
                            hotel != null ? hotel.name : HotelAdminSampleData.hotelNombre)));
        }
    }

    private String valueOrUnavailable(String value) {
        return value == null || value.trim().isEmpty()
                ? getString(R.string.hoteladmin_perfil_sin_dato) : value;
    }

    static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "A";
        String[] words = name.trim().split("\\s+");
        String result = new String(Character.toChars(words[0].codePointAt(0)));
        if (words.length > 1) result += new String(Character.toChars(words[words.length - 1].codePointAt(0)));
        return result.toUpperCase(Locale.ROOT);
    }

    private void confirmarSalida() {
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.hoteladmin_perfil_confirmar_salida)
                .setMessage(R.string.hoteladmin_perfil_mensaje_salida)
                .setNegativeButton(R.string.hoteladmin_perfil_cancelar, null)
                .setPositiveButton(R.string.hoteladmin_cerrar_sesion, (confirmation, which) -> {
                    SessionRepository.cerrar(this);
                    startActivity(new Intent(this, LoginActivity.class)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
                }).create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setTextColor(getColor(R.color.io_danger_text));
            dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE).setTextColor(getColor(R.color.io_navy));
        });
        dialog.show();
    }
}
