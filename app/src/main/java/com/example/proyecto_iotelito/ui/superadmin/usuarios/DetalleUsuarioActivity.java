package com.example.proyecto_iotelito.ui.superadmin.usuarios;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;

import com.example.proyecto_iotelito.R;
import com.example.proyecto_iotelito.databinding.ActivitySuperadminDetalleUsuarioBinding;
import com.example.proyecto_iotelito.model.superadmin.AdminUser;
import com.example.proyecto_iotelito.model.superadmin.ManagedHotel;
import com.example.proyecto_iotelito.ui.superadmin.SuperadminViewModel;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.util.Collections;
import java.util.List;

public class DetalleUsuarioActivity extends AppCompatActivity {
    public static final String EXTRA_USER_ID = "user_id";
    public static final String EXTRA_USER_UID = "user_uid";
    private ActivitySuperadminDetalleUsuarioBinding binding;
    private AdminUser user;
    private List<ManagedHotel> hotels = Collections.emptyList();
    private SuperadminViewModel model;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySuperadminDetalleUsuarioBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.btnToggleUser.setEnabled(false);
        binding.btnToggleUser.setOnClickListener(v -> { if (user != null) confirmStatusChange(); });
        model = new ViewModelProvider(this).get(SuperadminViewModel.class);
        String uid = getIntent().getStringExtra(EXTRA_USER_UID);
        model.hotelsState().observe(this, state -> {
            hotels = state != null && state.hotels != null ? state.hotels : Collections.emptyList();
            if (user != null) renderHotel();
        });
        model.usersState().observe(this, state -> {
            if (state.loading) {
                com.example.proyecto_iotelito.ui.common.LoadingOverlay.mostrar(this, "Cargando usuario…");
            } else {
                com.example.proyecto_iotelito.ui.common.LoadingOverlay.ocultar(this);
            }
            user = null;
            for (AdminUser row : state.users) if (row.uid != null && row.uid.equals(uid)) user = row;
            binding.btnToggleUser.setEnabled(canChange() && !Boolean.TRUE.equals(model.busy().getValue()));
            if (user != null) render();
            else {
                binding.tvName.setText(state.loading ? "Cargando usuario…" : "Usuario no disponible");
                binding.tvEmail.setText(state.error == null ? "No se encontró un perfil con ese UID." : state.error);
                binding.tvDocument.setText("—"); binding.tvPhone.setText("—"); binding.tvRole.setText("—");
                binding.rowHotel.setVisibility(View.GONE);
                binding.tvRegistered.setText("—"); binding.tvLastAccess.setText("—"); binding.tvStatus.setText("—");
                binding.tvInitials.setText("?");
            }
        });
        model.busy().observe(this, busy -> binding.btnToggleUser.setEnabled(canChange() && !busy));
        model.result().observe(this, result -> {
            if (result.consume()) Snackbar.make(binding.getRoot(), result.error == null
                    ? getString(R.string.superadmin_user_status_updated) : result.error, Snackbar.LENGTH_LONG).show();
        });
    }

    private void render() {
        String[] names = user.name.trim().split("\\s+");
        String initials = names[0].substring(0, 1) + names[Math.min(1, names.length - 1)].substring(0, 1);
        binding.tvInitials.setText(initials.toUpperCase(java.util.Locale.ROOT));
        binding.tvName.setText(user.name);
        binding.tvStatus.setText(user.active ? R.string.superadmin_filter_active : R.string.superadmin_filter_inactive);
        binding.tvStatus.setTextColor(ContextCompat.getColor(this, user.active ? R.color.io_success_text : R.color.io_danger_text));
        binding.tvStatus.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(this,
                user.active ? R.color.io_success_bg : R.color.io_danger_bg)));
        binding.tvDocument.setText(valorSeguro(user.document));
        binding.tvPhone.setText(valorSeguro(user.phone));
        binding.tvEmail.setText(valorSeguro(user.email));
        binding.tvRole.setText(valorSeguro(user.role));
        renderHotel();
        binding.tvRegistered.setText(valorSeguro(user.registeredAt));
        binding.tvLastAccess.setText(valorSeguro(user.lastAccess));
        binding.btnToggleUser.setText("Taxista".equals(user.role) ? "Gestionar taxista" : getString(user.active ? R.string.superadmin_deactivate_user : R.string.superadmin_activate_user));
        int color = ContextCompat.getColor(this, user.active ? R.color.io_danger_text : R.color.io_teal);
        binding.btnToggleUser.setTextColor(color);
        binding.btnToggleUser.setStrokeColor(ColorStateList.valueOf(color));
    }

    private String valorSeguro(String value) {
        return value == null || value.trim().isEmpty() ? "No registrado" : value.trim();
    }

    private void renderHotel() {
        if (user == null) return;
        boolean showHotel = "Administrador".equals(user.role)
                || "Administrador de hotel".equals(user.role)
                || user.hotelId != null;
        if (!showHotel) {
            binding.rowHotel.setVisibility(View.GONE);
            return;
        }
        String hotelLabel = "Sin asignar";
        if (user.hotelId != null) {
            hotelLabel = "Hotel #" + user.hotelId;
            for (ManagedHotel h : hotels) {
                if (h.id == user.hotelId) {
                    hotelLabel = h.name;
                    break;
                }
            }
        }
        binding.tvHotel.setText(hotelLabel);
        binding.rowHotel.setVisibility(View.VISIBLE);
    }

    private void confirmStatusChange() {
        final AdminUser selected = user;
        if (selected == null) return;
        if ("Taxista".equals(selected.role)) {
            startActivity(new android.content.Intent(this, TaxistasAdminActivity.class).putExtra(TaxistasAdminActivity.EXTRA_EMAIL, selected.email));
            return;
        }
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_superadmin_deactivate_reason, null);
        EditText reason = dialogView.findViewById(R.id.et_reason);
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(selected.active ? R.string.superadmin_deactivate_question : R.string.superadmin_activate_question)
                .setMessage(getString(selected.active ? R.string.superadmin_deactivate_message : R.string.superadmin_activate_message, selected.name))
                .setNegativeButton(R.string.superadmin_cancel, null)
                .setPositiveButton(R.string.superadmin_confirm, null);
        if (selected.active) {
            dialog.setView(dialogView);
        }
        androidx.appcompat.app.AlertDialog shown = dialog.show();
        shown.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            String text = reason.getText() == null ? "" : reason.getText().toString();
            String error = selected.active ? com.example.proyecto_iotelito.data.superadmin.SuperadminFormValidation
                    .reason(text) : null;
            if (error != null) { com.example.proyecto_iotelito.ui.common.ErrorCampo.mostrar(reason, error); reason.requestFocus(); return; }
            model.remoteUserStatus(selected.uid, !selected.active, text.trim());
            shown.dismiss();
        });
        if (shown.getWindow() != null) {
            shown.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private boolean canChange() {
        return user != null && user.uid != null && !"Superadmin".equals(user.role);
    }
}
