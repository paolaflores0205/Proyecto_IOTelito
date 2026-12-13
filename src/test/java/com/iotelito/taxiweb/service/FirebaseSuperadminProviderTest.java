package com.iotelito.taxiweb.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.iotelito.taxiweb.repository.UsuarioRepository;
import com.iotelito.taxiweb.model.Usuario;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import java.net.http.*;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class FirebaseSuperadminProviderTest {
    @SuppressWarnings("unchecked")
    private HttpResponse<String> response(int status, String body) {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        return response;
    }

    @Test
    void rejectsWrongPasswordWithoutWritingSql() throws Exception {
        HttpClient http = mock(HttpClient.class);
        UsuarioRepository users = mock(UsuarioRepository.class);
        doReturn(response(400, "{}")).when(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        var provider = new FirebaseSuperadminProvider(new ObjectMapper(), users, "key", "demo", http);
        assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated("a@example.com", "wrong")));
        verifyNoInteractions(users);
    }

    @Test
    void rejectsInactiveOrNonSuperadminProfiles() throws Exception {
        for (String profile : new String[] {
                "{\"fields\":{\"role\":{\"stringValue\":\"CLIENT\"},\"active\":{\"booleanValue\":true}}}",
                "{\"fields\":{\"role\":{\"stringValue\":\"SUPERADMIN\"},\"active\":{\"booleanValue\":false}}}"}) {
            HttpClient http = mock(HttpClient.class);
            UsuarioRepository users = mock(UsuarioRepository.class);
            doReturn(response(200, "{\"localId\":\"uid\",\"idToken\":\"token\"}"), response(200, profile))
                    .when(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
            var provider = new FirebaseSuperadminProvider(new ObjectMapper(), users, "key", "demo", http);
            assertThrows(BadCredentialsException.class, () -> provider.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated("a@example.com", "password")));
            verifyNoInteractions(users);
        }
    }

    @Test
    void linksVerifiedSuperadminWithoutSavingPassword() throws Exception {
        HttpClient http = mock(HttpClient.class);
        UsuarioRepository users = mock(UsuarioRepository.class);
        when(users.findByCorreo("a@example.com")).thenReturn(Optional.empty());
        doReturn(response(200, "{\"localId\":\"uid\",\"idToken\":\"token\"}"),
                        response(200, "{\"fields\":{\"role\":{\"stringValue\":\"SUPERADMIN\"},\"active\":{\"booleanValue\":true}}}"))
                .when(http).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        var provider = new FirebaseSuperadminProvider(new ObjectMapper(), users, "key", "demo", http);
        var result = provider.authenticate(UsernamePasswordAuthenticationToken.unauthenticated("a@example.com", "password"));
        assertTrue(result.isAuthenticated());
        assertNull(result.getCredentials());
        verify(users).save(argThat((Usuario u) -> "uid".equals(u.getFirebaseUid()) && u.getPasswordHash() == null));
    }
}
