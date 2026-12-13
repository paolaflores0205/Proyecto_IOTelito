package com.iotelito.taxiweb;

import com.iotelito.taxiweb.repository.LogSistemaRepository;
import com.iotelito.taxiweb.repository.TaxistaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/** El panel del superadmin exige sesión; antes cualquiera podía abrir /superadmin/... */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SeguridadPanelTest {

    private static final String ADMIN = "admin@iotelito.com";

    @Autowired
    private MockMvc mvc;

    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private com.iotelito.taxiweb.service.FirebaseSuperadminProvider firebaseProvider;

    @org.junit.jupiter.api.BeforeEach
    void firebaseLogin() {
        org.mockito.Mockito.when(firebaseProvider.supports(org.mockito.ArgumentMatchers.any()))
                .thenReturn(true);
        org.mockito.Mockito.when(firebaseProvider.authenticate(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> {
                    org.springframework.security.core.Authentication request = invocation.getArgument(0);
                    if (!ADMIN.equals(request.getName()) || !"admin123".equals(request.getCredentials())) {
                        throw new org.springframework.security.authentication.BadCredentialsException("Invalid");
                    }
                    return org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                            ADMIN, null, java.util.List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_SUPERADMIN")));
                });
    }

    @Autowired
    private TaxistaRepository taxistaRepository;

    @Autowired
    private LogSistemaRepository logRepository;

    @Autowired
    private com.iotelito.taxiweb.repository.UsuarioRepository usuarios;

    @Autowired
    private com.iotelito.taxiweb.service.TaxistaService servicioTaxistas;

    @Test
    void flotaSoloIncluyeAprobadosHabilitadosSegunDisponibilidad() {
        for (Boolean disponible : new Boolean[]{null, true, false}) {
            var lista = servicioTaxistas.listarPorDisponibilidadPaginado(disponible,
                    org.springframework.data.domain.PageRequest.of(0, 100));
            assertThat(lista.getContent()).allSatisfy(t -> {
                assertThat(t.getEstadoSolicitud()).isEqualTo(com.iotelito.taxiweb.model.EstadoSolicitudTaxista.APROBADO);
                assertThat(t.getUsuario().getActivo()).isTrue();
                assertThat(t.getDisponible()).isEqualTo(disponible == null || disponible);
            });
        }
    }

    @Test
    void recordarSesionRestauraAccesoSinCookieDeSesion() throws Exception {
        var login = mvc.perform(post("/login").secure(true).with(csrf())
                        .param("correo", ADMIN).param("password", "admin123").param("remember-me", "true"))
                .andExpect(authenticated()).andReturn();
        var cookie = login.getResponse().getCookie("remember-me");
        assertThat(cookie).isNotNull();
        assertThat(cookie.getMaxAge()).isEqualTo(14 * 24 * 60 * 60);
        assertThat(cookie.getSecure()).isTrue();
        mvc.perform(get("/superadmin/dashboard").secure(true).cookie(cookie))
                .andExpect(status().isOk()).andExpect(authenticated().withUsername(ADMIN));
    }

    @Test
    void elPanelPideIniciarSesion() throws Exception {
        for (String ruta : new String[]{"/superadmin/dashboard", "/superadmin/taxistas", "/superadmin/reportes/exportar"}) {
            mvc.perform(get(ruta))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("http://localhost/"));
        }
    }

    @Test
    void entraConLaContrasenaCorrecta() throws Exception {
        mvc.perform(formLogin("/login").userParameter("correo").passwordParam("password").user(ADMIN).password("admin123"))
                .andExpect(authenticated().withUsername(ADMIN).withRoles("SUPERADMIN"))
                .andExpect(redirectedUrl("/superadmin/dashboard"));
    }

    @Test
    void noEntraConContrasenaIncorrectaNiConUnTaxista() throws Exception {
        mvc.perform(formLogin("/login").userParameter("correo").passwordParam("password").user(ADMIN).password("otra"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/?error"));
        mvc.perform(formLogin("/login").userParameter("correo").passwordParam("password").user("maria.demo@iotelito.com").password("demo123"))
                .andExpect(unauthenticated());
    }

    @Test
    void elLoginSinTokenCsrfSeRechaza() throws Exception {
        mvc.perform(post("/login").param("correo", ADMIN).param("password", "admin123"))
                .andExpect(status().isForbidden());
    }

    @Test
    void conSesionSeVenElPanelYLosDocumentos() throws Exception {
        mvc.perform(get("/superadmin/dashboard").with(user(ADMIN).roles("SUPERADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("web-dashboard-taxistas"));
        mvc.perform(get("/superadmin/taxistas").param("q", "PE4321").with(user(ADMIN).roles("SUPERADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Pasaporte PE4321698")));
    }

    @Test
    void aprobarExigeTokenCsrfYQuedaRegistrado() throws Exception {
        Long carlos = taxistaRepository.findAll().stream()
                .filter(t -> t.getUsuario().getCorreo().equals("carlos.demo@iotelito.com"))
                .findFirst().orElseThrow().getId();
        long logs = logRepository.count();

        mvc.perform(post("/superadmin/taxistas/{id}/aprobar", carlos).with(user(ADMIN).roles("SUPERADMIN")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/superadmin/taxistas/{id}/aprobar", carlos).with(user(ADMIN).roles("SUPERADMIN")).with(csrf()))
                .andExpect(redirectedUrl("/superadmin/taxistas/" + carlos));

        assertThat(logRepository.count()).isEqualTo(logs + 1);
        assertThat(taxistaRepository.findById(carlos).orElseThrow().getUsuario().getActivo()).isTrue();
    }

    @Test
    void todasLasVistasDelPanelCargan() throws Exception {
        var admin = usuarios.findByCorreo(ADMIN).orElseThrow();
        admin.setApellidos("");
        usuarios.saveAndFlush(admin);
        Long id = taxistaRepository.findAll().get(0).getId();
        String[] rutas = {"/superadmin/dashboard", "/superadmin/perfil", "/superadmin/notificaciones",
                "/superadmin/taxistas", "/superadmin/taxistas/" + id, "/superadmin/solicitudes/evaluar",
                "/superadmin/taxistas/" + id + "/evaluar", "/superadmin/taxistas/flota", "/superadmin/reportes",
                "/superadmin/reportes/exportar"};
        for (String ruta : rutas) {
            var result = mvc.perform(get(ruta).with(user(ADMIN).roles("SUPERADMIN")))
                    .andExpect(status().isOk()).andReturn();
            if (!ruta.endsWith("exportar")) {
                var folder = java.nio.file.Path.of("target/responsive");
                java.nio.file.Files.createDirectories(folder);
                java.nio.file.Files.writeString(folder.resolve(ruta.replace('/', '_') + ".html"),
                        result.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        mvc.perform(get("/superadmin/reportes/exportar").with(user(ADMIN).roles("SUPERADMIN")))
                .andExpect(content().string(containsString("tipo_documento,numero_documento")))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("PE4321698"))));
    }

    @Test
    void cerrarSesionVuelveAlInicio() throws Exception {
        mvc.perform(get("/logout").with(user(ADMIN).roles("SUPERADMIN")))
                .andExpect(redirectedUrl("/?salio"));
    }

    @Test
    void detalleSoloPermiteEvaluarSolicitudesPendientes() throws Exception {
        var taxista = taxistaRepository.findAll().get(0);
        for (var estado : com.iotelito.taxiweb.model.EstadoSolicitudTaxista.values()) {
            taxista.setEstadoSolicitud(estado);
            taxistaRepository.saveAndFlush(taxista);
            var respuesta = mvc.perform(get("/superadmin/taxistas/" + taxista.getId())
                    .with(user(ADMIN).roles("SUPERADMIN"))).andExpect(status().isOk());
            String disponibilidad = "/taxistas/" + taxista.getId() + "/disponibilidad";
            if (estado == com.iotelito.taxiweb.model.EstadoSolicitudTaxista.APROBADO) {
                respuesta.andExpect(content().string(containsString(disponibilidad)));
            } else {
                respuesta.andExpect(content().string(org.hamcrest.Matchers.not(containsString(disponibilidad))));
                long logsAntes = logRepository.count();
                mvc.perform(post("/superadmin/taxistas/" + taxista.getId() + "/disponibilidad")
                                .param("disponible", "true").with(user(ADMIN).roles("SUPERADMIN")).with(csrf()))
                        .andExpect(redirectedUrl("/superadmin/taxistas/" + taxista.getId()));
                assertThat(logRepository.count()).isEqualTo(logsAntes);
            }
            if (estado == com.iotelito.taxiweb.model.EstadoSolicitudTaxista.PENDIENTE) {
                respuesta.andExpect(content().string(containsString("/taxistas/" + taxista.getId() + "/aprobar")));
                respuesta.andExpect(content().string(containsString("/taxistas/" + taxista.getId() + "/rechazar")));
            } else {
                respuesta.andExpect(content().string(org.hamcrest.Matchers.not(containsString("/taxistas/" + taxista.getId() + "/aprobar"))));
                respuesta.andExpect(content().string(org.hamcrest.Matchers.not(containsString("/taxistas/" + taxista.getId() + "/rechazar"))));
                respuesta.andExpect(content().string(containsString("Estado de solicitud: " + estado)));
            }
        }
    }

    @Test
    void elRegistroDeTaxistasEsPublico() throws Exception {
        mvc.perform(get("/taxistas/registro"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Carné de extranjería")));
    }

    @Test
    void tokenDeRegistroSeRenuevaSinDesactivarCsrf() throws Exception {
        var result = mvc.perform(get("/taxistas/registro/csrf"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header().string("Cache-Control", "no-store"))
                .andReturn();
        String token = com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.token");
        var session = (org.springframework.mock.web.MockHttpSession) result.getRequest().getSession(false);
        mvc.perform(post("/taxistas/registro").session(session).param("_csrf", token))
                .andExpect(status().isOk()).andExpect(view().name("registro-taxista"));
        mvc.perform(post("/taxistas/registro").session(session).param("_csrf", "expired"))
                .andExpect(status().isForbidden());
    }
}
