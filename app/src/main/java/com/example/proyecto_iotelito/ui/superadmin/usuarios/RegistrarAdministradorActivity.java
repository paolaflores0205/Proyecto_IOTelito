package com.example.proyecto_iotelito.ui.superadmin.usuarios;

import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;

import com.example.proyecto_iotelito.data.ClientProfileCodec;
import com.example.proyecto_iotelito.data.superadmin.FirebaseHotelAdminRegistrar;
import com.example.proyecto_iotelito.data.superadmin.HotelAdminRegistration;
import com.example.proyecto_iotelito.databinding.ActivitySuperadminRegistrarAdminBinding;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Map;

/** El superadmin registra un administrador de hotel; luego lo asigna desde Hoteles. */
public class RegistrarAdministradorActivity extends AppCompatActivity {
    private ActivitySuperadminRegistrarAdminBinding binding;
    private boolean registrando;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySuperadminRegistrarAdminBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        binding.toolbar.setNavigationOnClickListener(v -> finish());
        com.example.proyecto_iotelito.ui.common.FormKeyboard.attach(this, binding.scrollRegistroAdmin,
                binding.etNombres, binding.etApellidos, binding.etDocumento, binding.etTelefono, binding.etCorreo);
        View.OnClickListener elegirTipo = v -> elegirTipoDocumento();
        binding.etTipoDocumento.setOnClickListener(elegirTipo);
        binding.layoutTipoDocumento.setEndIconOnClickListener(elegirTipo);
        aplicarTipo(String.valueOf(binding.etTipoDocumento.getText()));
        binding.btnRegistrarAdmin.setOnClickListener(v -> registrar());
    }

    private void elegirTipoDocumento() {
        String[] docs = ClientProfileCodec.DOCUMENTS;
        String actual = String.valueOf(binding.etTipoDocumento.getText());
        int seleccionado = 0;
        for (int i = 0; i < docs.length; i++) if (docs[i].equals(actual)) seleccionado = i;
        new MaterialAlertDialogBuilder(this)
                .setTitle("Tipo de documento")
                .setSingleChoiceItems(docs, seleccionado, (dialog, which) -> {
                    binding.etTipoDocumento.setText(docs[which]);
                    aplicarTipo(docs[which]);
                    dialog.dismiss();
                })
                .show();
    }

    private void aplicarTipo(String tipo) {
        boolean dni = "DNI".equals(tipo);
        binding.etDocumento.setInputType(dni ? InputType.TYPE_CLASS_NUMBER
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        binding.etDocumento.setFilters(new InputFilter[]{new InputFilter.LengthFilter(dni ? 8 : 12)});
        binding.etDocumento.setHint(dni ? "8 dígitos" : "Letras y números");
    }

    private void registrar() {
        if (registrando) return;
        TextInputLayout[] layouts = {binding.layoutNombres, binding.layoutApellidos, binding.layoutDocumento,
                binding.layoutTelefono, binding.layoutCorreo};
        for (TextInputLayout layout : layouts) layout.setError(null);
        String nombres = texto(binding.etNombres), apellidos = texto(binding.etApellidos);
        String tipo = texto(binding.etTipoDocumento), documento = texto(binding.etDocumento);
        String telefono = texto(binding.etTelefono), correo = texto(binding.etCorreo);
        Map<String, String> errores = HotelAdminRegistration.errores(nombres, apellidos, tipo, documento, telefono, correo);
        if (errores.containsKey("nombres")) binding.layoutNombres.setError(errores.get("nombres"));
        if (errores.containsKey("apellidos")) binding.layoutApellidos.setError(errores.get("apellidos"));
        if (errores.containsKey("documento")) binding.layoutDocumento.setError(errores.get("documento"));
        if (errores.containsKey("telefono")) binding.layoutTelefono.setError(errores.get("telefono"));
        if (errores.containsKey("correo")) binding.layoutCorreo.setError(errores.get("correo"));
        if (!errores.isEmpty()) return;
        if (!com.example.proyecto_iotelito.data.ConexionCliente.disponible(this)) {
            mensaje("Sin conexión", "Conéctate a internet para registrar al administrador.", false); return;
        }
        setRegistrando(true);
        FirebaseHotelAdminRegistrar.registrar(getApplicationContext(), nombres, apellidos, tipo, documento,
                telefono, correo, (uid, error, aviso) -> {
                    if (isFinishing() || isDestroyed()) return;
                    setRegistrando(false);
                    if (error != null) {
                        if (error.startsWith("Ya existe una cuenta")) binding.layoutCorreo.setError(error);
                        else mensaje("No se registró", error, false);
                        return;
                    }
                    String email = HotelAdminRegistration.correo(correo);
                    mensaje("Administrador registrado", (aviso == null
                            ? "Le enviamos un correo a " + email + " para que cree su contraseña."
                            : aviso) + "\n\nAhora asígnale un hotel desde Hoteles → detalle del hotel → Asignar administrador.", true);
                });
    }

    private void setRegistrando(boolean value) {
        registrando = value;
        binding.btnRegistrarAdmin.setEnabled(!value);
        binding.btnRegistrarAdmin.setText(value ? "" : "Registrar administrador");
        binding.progressRegistrarAdmin.setVisibility(value ? View.VISIBLE : View.GONE);
    }

    private void mensaje(String titulo, String texto, boolean cerrar) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(titulo)
                .setMessage(texto)
                .setCancelable(!cerrar)
                .setPositiveButton("Entendido", (d, w) -> { if (cerrar) finish(); })
                .show();
    }

    private static String texto(android.widget.TextView view) {
        return view.getText() == null ? "" : view.getText().toString().trim();
    }
}
