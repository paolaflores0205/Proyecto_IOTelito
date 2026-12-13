package com.iotelito.taxiweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.iotelito.taxiweb.model.Rol;
import com.iotelito.taxiweb.model.Usuario;
import com.iotelito.taxiweb.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Checks the password with Firebase Auth and authorization with the user's Firestore profile. */
@Component
public class FirebaseSuperadminProvider implements AuthenticationProvider {
    private final ObjectMapper json;
    private final UsuarioRepository usuarios;
    private final String apiKey;
    private final String project;
    private final HttpClient http;

    @org.springframework.beans.factory.annotation.Autowired
    public FirebaseSuperadminProvider(ObjectMapper json, UsuarioRepository usuarios,
            @Value("${iotelito.firebase.web-api-key:}") String apiKey,
            @Value("${iotelito.firebase.project-id}") String project) {
        this(json, usuarios, apiKey, project,
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    }

    FirebaseSuperadminProvider(ObjectMapper json, UsuarioRepository usuarios,
            String apiKey, String project, HttpClient http) {
        this.http = http;
        this.json = json;
        this.usuarios = usuarios;
        this.apiKey = apiKey;
        this.project = project;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        if (apiKey.isBlank()) {
            throw new AuthenticationServiceException("Firebase login is not configured");
        }
        String email = authentication.getName().trim().toLowerCase(Locale.ROOT);
        try {
            HttpRequest signIn = HttpRequest.newBuilder(URI.create(
                    "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=" + apiKey))
                    .timeout(Duration.ofSeconds(10)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of(
                            "email", email, "password", authentication.getCredentials().toString(),
                            "returnSecureToken", true)))).build();
            HttpResponse<String> auth = http.send(signIn, HttpResponse.BodyHandlers.ofString());
            if (auth.statusCode() == 400 || auth.statusCode() == 401) {
                throw new BadCredentialsException("Credenciales invalidas");
            }
            if (auth.statusCode() != 200) throw new AuthenticationServiceException("Firebase Auth unavailable");
            JsonNode session = json.readTree(auth.body());
            String uid = session.path("localId").asText();
            String token = session.path("idToken").asText();
            if (uid.isBlank() || token.isBlank()) throw new BadCredentialsException("Credenciales invalidas");
            HttpRequest profileRequest = HttpRequest.newBuilder(URI.create(
                    "https://firestore.googleapis.com/v1/projects/" + project
                            + "/databases/(default)/documents/users/" + uid))
                    .timeout(Duration.ofSeconds(10)).header("Authorization", "Bearer " + token).GET().build();
            HttpResponse<String> profileResponse = http.send(profileRequest, HttpResponse.BodyHandlers.ofString());
            if (profileResponse.statusCode() == 403 || profileResponse.statusCode() == 404) {
                throw new BadCredentialsException("Superadmin no autorizado");
            }
            if (profileResponse.statusCode() != 200) throw new AuthenticationServiceException("Firestore unavailable");
            JsonNode fields = json.readTree(profileResponse.body()).path("fields");
            if (!"SUPERADMIN".equals(fields.path("role").path("stringValue").asText())
                    || !fields.path("active").path("booleanValue").asBoolean(false)) {
                throw new BadCredentialsException("Superadmin no autorizado");
            }
            // Preserve the SQL identity used by the panel and audit records; never copy a password.
            Usuario user = usuarios.findByCorreo(email).orElseGet(Usuario::new);
            if (user.getId() != null && (user.getRol() != Rol.SUPERADMIN
                    || (user.getFirebaseUid() != null && !uid.equals(user.getFirebaseUid())))) {
                throw new BadCredentialsException("La identidad web no coincide");
            }
            user.setCorreo(email);
            user.setFirebaseUid(uid);
            user.setRol(Rol.SUPERADMIN);
            user.setActivo(true);
            user.setNombres(fields.path("name").path("stringValue").asText("Superadmin"));
            if (user.getApellidos() == null) user.setApellidos("");
            usuarios.save(user);
            return UsernamePasswordAuthenticationToken.authenticated(email, null,
                    List.of(new SimpleGrantedAuthority("ROLE_SUPERADMIN")));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AuthenticationServiceException("Firebase login interrupted");
        } catch (java.io.IOException e) {
            throw new AuthenticationServiceException("Firebase login unavailable");
        }
    }

    @Override
    public boolean supports(Class<?> type) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(type);
    }
}
