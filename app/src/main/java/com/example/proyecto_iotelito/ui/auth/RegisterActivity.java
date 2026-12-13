package com.example.proyecto_iotelito.ui.auth;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.util.Patterns;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.proyecto_iotelito.R;
import com.google.firebase.FirebaseNetworkException;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.auth.UserProfileChangeRequest;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.time.LocalDate;

public class RegisterActivity extends AppCompatActivity {

    private TextInputLayout namesLayout;
    private TextInputLayout lastnamesLayout;
    private TextInputLayout documentLayout;
    private TextInputLayout birthdateLayout;
    private TextInputLayout emailLayout;
    private TextInputLayout passwordLayout;
    private TextInputLayout confirmPasswordLayout;
    private TextInputLayout phoneLayout;
    private TextInputLayout addressLayout;

    private TextInputEditText namesEditText;
    private TextInputEditText lastnamesEditText;
    private TextInputEditText documentEditText;
    private TextInputEditText birthdateEditText;
    private TextInputEditText emailEditText;
    private TextInputEditText passwordEditText;
    private TextInputEditText confirmPasswordEditText;
    private TextInputEditText phoneEditText;
    private TextInputEditText addressEditText;
    private String fotoPreparada;
    private boolean preparandoFoto;
    private final androidx.activity.result.ActivityResultLauncher<String> fotoPicker = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
                if(uri==null)return;
                preparandoFoto=true;findViewById(R.id.btn_registrarme).setEnabled(false);
                com.example.proyecto_iotelito.data.ClientLocalTasks.run(this,this,
                        ()->com.example.proyecto_iotelito.data.ClientProfilePhotos.preparar(this,uri),path->{
                            fotoPreparada=path;preparandoFoto=false;findViewById(R.id.btn_registrarme).setEnabled(true);
                            com.example.proyecto_iotelito.data.HotelImageLoader.show(findViewById(R.id.iv_registro_foto),android.net.Uri.fromFile(new java.io.File(path)).toString());
                        },()->{preparandoFoto=false;findViewById(R.id.btn_registrarme).setEnabled(true);});
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        setupHeader();
        bindFields();
        setupBirthdateInput();
        com.example.proyecto_iotelito.ui.common.FormKeyboard.attach(this,findViewById(R.id.scroll_registro),
                namesEditText,lastnamesEditText,documentEditText,birthdateEditText,emailEditText,
                passwordEditText,confirmPasswordEditText,phoneEditText,addressEditText);
        if(savedInstanceState!=null)fotoPreparada=savedInstanceState.getString("foto_preparada");
        if(fotoPreparada!=null)com.example.proyecto_iotelito.data.HotelImageLoader.show(findViewById(R.id.iv_registro_foto),android.net.Uri.fromFile(new java.io.File(fotoPreparada)).toString());
        findViewById(R.id.btn_registro_foto).setOnClickListener(v->fotoPicker.launch("image/*"));
        View.OnClickListener elegirTipo = v -> {
            String[] docs = com.example.proyecto_iotelito.data.ClientProfileCodec.DOCUMENTS;
            String actual = ((TextView) findViewById(R.id.register_document_type_edit_text)).getText().toString();
            int seleccionado = 0;
            for (int i = 0; i < docs.length; i++) {
                if (docs[i].equals(actual)) { seleccionado = i; break; }
            }
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle("Tipo de documento")
                    .setSingleChoiceItems(docs, seleccionado, (dialog, which) -> {
                        ((TextView) findViewById(R.id.register_document_type_edit_text)).setText(docs[which]);
                        documentEditText.setInputType(which == 0
                                ? android.text.InputType.TYPE_CLASS_NUMBER
                                : android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
                        documentEditText.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(which == 0 ? 8 : 12)});
                        dialog.dismiss();
                    })
                    .show();
        };
        findViewById(R.id.register_document_type_edit_text).setOnClickListener(elegirTipo);
        ((TextInputLayout)findViewById(R.id.register_document_type_layout)).setEndIconOnClickListener(elegirTipo);
        findViewById(R.id.btn_registrarme).setOnClickListener(v -> attemptRegister());
    }

    private void attemptRegister() {
        clearErrors();
        if(preparandoFoto)return;
        if(!com.example.proyecto_iotelito.data.ConexionCliente.disponible(this)){
            Toast.makeText(this,R.string.cliente_sin_conexion,Toast.LENGTH_LONG).show();return;
        }

        String names = valueOf(namesEditText.getText());
        String lastnames = valueOf(lastnamesEditText.getText());
        String document = valueOf(documentEditText.getText()).toUpperCase(java.util.Locale.ROOT);
        String documentType=((TextView)findViewById(R.id.register_document_type_edit_text)).getText().toString();
        String birthdate = valueOf(birthdateEditText.getText());
        String email = valueOf(emailEditText.getText());
        String password = passwordEditText.getText() == null ? "" : passwordEditText.getText().toString();
        String confirmPassword = confirmPasswordEditText.getText() == null ? "" : confirmPasswordEditText.getText().toString();
        String phone = valueOf(phoneEditText.getText()).replace(" ", "");
        String address = valueOf(addressEditText.getText());
        boolean hasError = false;

        // Mismas reglas que Editar perfil; cada error va en rojo debajo de su campo.
        java.util.Map<String,String> errores =
                com.example.proyecto_iotelito.data.ClientProfileCodec.erroresEditables(names, lastnames, phone, address);
        if (errores.containsKey("nombres")) { namesLayout.setError(errores.get("nombres")); hasError = true; }
        if (errores.containsKey("apellidos")) { lastnamesLayout.setError(errores.get("apellidos")); hasError = true; }
        if (errores.containsKey("telefono")) { phoneLayout.setError(errores.get("telefono")); hasError = true; }
        if (errores.containsKey("domicilio")) { addressLayout.setError(errores.get("domicilio")); hasError = true; }
        try { com.example.proyecto_iotelito.data.ClientProfileCodec.validarDocumento(documentType,document); }
        catch(IllegalArgumentException error){documentLayout.setError(error.getMessage());hasError=true;}
        if (!isAdultBirthdate(birthdate)) {
            birthdateLayout.setError(getString(R.string.register_error_birthdate));
            hasError = true;
        }
        if (TextUtils.isEmpty(email) || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailLayout.setError(getString(R.string.register_error_email));
            hasError = true;
        }
        String errorPassword = com.example.proyecto_iotelito.data.ClientProfileCodec.errorContrasena(password);
        if (errorPassword != null) {
            passwordLayout.setError(errorPassword);
            hasError = true;
        }
        if (TextUtils.isEmpty(confirmPassword) || !password.equals(confirmPassword)) {
            confirmPasswordLayout.setError(getString(R.string.new_password_error_match));
            hasError = true;
        }
        if (hasError) return;

        final java.util.Map<String,Object> registration;
        try {
            registration=com.example.proyecto_iotelito.data.ClientProfileCodec.registro(names,lastnames,
                    documentType,document,birthdate,phone,address,LocalDate.now(java.time.ZoneId.of("America/Lima")));
        } catch(IllegalArgumentException error) {
            Toast.makeText(this,error.getMessage(),Toast.LENGTH_LONG).show();return;
        }

        setRegistrando(true);
        FirebaseAuth auth = FirebaseAuth.getInstance();
        auth.createUserWithEmailAndPassword(email, password).addOnCompleteListener(this, task -> {
            if (!task.isSuccessful()) {
                setRegistrando(false);
                Exception error = task.getException();
                if (error instanceof FirebaseAuthUserCollisionException) {
                    emailLayout.setError(getString(R.string.register_error_email_exists));
                } else {
                    Toast.makeText(this, error instanceof FirebaseNetworkException
                            ? R.string.register_error_network : R.string.register_error_generic,
                            Toast.LENGTH_LONG).show();
                }
                return;
            }

            FirebaseUser user = auth.getCurrentUser();
            if (user == null) {
                setRegistrando(false);
                Toast.makeText(this, R.string.register_error_generic, Toast.LENGTH_LONG).show();
                return;
            }
            String fullName = names + " " + lastnames;

            java.util.Map<String, Object> profile = new java.util.HashMap<>(registration);
            profile.put("uid", user.getUid());
            profile.put("email", user.getEmail());
            profile.put("createdAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            profile.put("updatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            com.example.proyecto_iotelito.data.FirebaseProfileRepository.createClient(user.getUid(), profile)
                    .addOnSuccessListener(unused -> {
                        Runnable finalizar = () -> {
                            if (fotoPreparada == null) { terminarRegistro(user, false); return; }
                            com.example.proyecto_iotelito.data.PerfilRepository.guardarRemoto(this, user.getUid(), names, lastnames, phone, address, fotoPreparada)
                                    .addOnSuccessListener(saved -> terminarRegistro(user, false))
                                    .addOnFailureListener(error -> terminarRegistro(user, true));
                        };
                        user.updateProfile(new UserProfileChangeRequest.Builder().setDisplayName(fullName).build())
                                .addOnCompleteListener(profileTask -> finalizar.run());
                    })
                    .addOnFailureListener(error -> {
                        auth.signOut();
                        setRegistrando(false);
                        Toast.makeText(this, "Se creó la cuenta, pero no su perfil. Solicita al administrador completar users; no vuelvas a crear la cuenta.",
                                Toast.LENGTH_LONG).show();
                    });
        });
    }

    private void setRegistrando(boolean cargando) {
        com.google.android.material.button.MaterialButton btn = findViewById(R.id.btn_registrarme);
        btn.setClickable(!cargando);
        btn.setFocusable(!cargando);
        btn.setText(cargando ? "" : getString(R.string.register_button));
        findViewById(R.id.progress_registrar).setVisibility(cargando ? View.VISIBLE : View.GONE);
        findViewById(R.id.tv_registro_cargando).setVisibility(cargando ? View.VISIBLE : View.GONE);
    }

    private void bindFields() {
        namesLayout = findViewById(R.id.register_names_layout);
        lastnamesLayout = findViewById(R.id.register_lastnames_layout);
        documentLayout = findViewById(R.id.register_document_layout);
        birthdateLayout = findViewById(R.id.register_birthdate_layout);
        emailLayout = findViewById(R.id.register_email_layout);
        passwordLayout = findViewById(R.id.register_password_layout);
        confirmPasswordLayout = findViewById(R.id.register_confirm_password_layout);
        phoneLayout = findViewById(R.id.register_phone_layout);
        addressLayout = findViewById(R.id.register_address_layout);

        namesEditText = findViewById(R.id.register_names_edit_text);
        lastnamesEditText = findViewById(R.id.register_lastnames_edit_text);
        documentEditText = findViewById(R.id.register_document_edit_text);
        birthdateEditText = findViewById(R.id.register_birthdate_edit_text);
        emailEditText = findViewById(R.id.register_email_edit_text);
        passwordEditText = findViewById(R.id.register_password_edit_text);
        confirmPasswordEditText = findViewById(R.id.register_confirm_password_edit_text);
        phoneEditText = findViewById(R.id.register_phone_edit_text);
        addressEditText = findViewById(R.id.register_address_edit_text);
    }

    private void clearErrors() {
        namesLayout.setError(null);
        lastnamesLayout.setError(null);
        documentLayout.setError(null);
        birthdateLayout.setError(null);
        emailLayout.setError(null);
        passwordLayout.setError(null);
        confirmPasswordLayout.setError(null);
        phoneLayout.setError(null);
        addressLayout.setError(null);
    }

    private void setupBirthdateInput() {
        birthdateEditText.setKeyListener(DigitsKeyListener.getInstance("0123456789/"));
        birthdateEditText.addTextChangedListener(new TextWatcher() {
            private boolean formatting;
            private int digitToDelete = -1;

            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
                digitToDelete = -1;
                if (count == 1 && after == 0 && text.charAt(start) == '/') {
                    int digitsBefore = 0;
                    for (int i = 0; i < start; i++) {
                        if (Character.isDigit(text.charAt(i))) digitsBefore++;
                    }
                    digitToDelete = digitsBefore - 1;
                }
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable text) {
                if (formatting) return;
                int selection = Math.max(0, birthdateEditText.getSelectionStart());
                int digitsBeforeCursor = 0;
                for (int i = 0; i < Math.min(selection, text.length()); i++) {
                    if (Character.isDigit(text.charAt(i))) digitsBeforeCursor++;
                }
                String digits = text.toString().replaceAll("\\D", "");
                if (digitToDelete >= 0 && digitToDelete < digits.length()) {
                    digits = digits.substring(0, digitToDelete) + digits.substring(digitToDelete + 1);
                    digitsBeforeCursor = Math.max(0, digitsBeforeCursor - 1);
                }
                if (digits.length() > 8) digits = digits.substring(0, 8);

                StringBuilder formatted = new StringBuilder(10);
                for (int i = 0; i < digits.length(); i++) {
                    formatted.append(digits.charAt(i));
                    if (i == 1 || i == 3) formatted.append('/');
                }
                if (!formatted.toString().contentEquals(text)) {
                    formatting = true;
                    text.replace(0, text.length(), formatted);
                    int cursor = 0;
                    int seenDigits = 0;
                    while (cursor < formatted.length() && seenDigits < digitsBeforeCursor) {
                        if (Character.isDigit(formatted.charAt(cursor))) seenDigits++;
                        cursor++;
                    }
                    while (cursor < formatted.length() && formatted.charAt(cursor) == '/') cursor++;
                    birthdateEditText.setSelection(cursor);
                    formatting = false;
                }
                digitToDelete = -1;
            }
        });
    }

    private boolean isAdultBirthdate(String value) {
        try{com.example.proyecto_iotelito.data.ClientProfileCodec.nacimientoIso(value,LocalDate.now(java.time.ZoneId.of("America/Lima")));return true;}
        catch(IllegalArgumentException error){return false;}
    }
    private void terminarRegistro(FirebaseUser user,boolean fotoPendiente){
        FirebaseUser current=FirebaseAuth.getInstance().getCurrentUser();
        if(current==null||!current.getUid().equals(user.getUid()))return;
        FirebaseAuth.getInstance().signOut();
        if(isFinishing()||isDestroyed())return;
        Toast.makeText(this,fotoPendiente?"Cuenta creada. La foto no se pudo subir; puedes añadirla después desde Editar perfil.":"Cuenta creada. Ya puedes iniciar sesión.",Toast.LENGTH_LONG).show();finish();
    }
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("foto_preparada",fotoPreparada);}

    private String valueOf(CharSequence value) {
        return value == null ? "" : value.toString().trim();
    }

    private void setupHeader() {
        View header = findViewById(R.id.sub_header);
        ImageView ivBack = header.findViewById(R.id.iv_back);
        TextView tvTitle = header.findViewById(R.id.tv_title);
        tvTitle.setText(R.string.register_title);
        ivBack.setOnClickListener(v -> finish());
    }
}
