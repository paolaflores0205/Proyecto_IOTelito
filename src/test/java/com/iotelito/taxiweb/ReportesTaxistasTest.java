package com.iotelito.taxiweb;

import com.iotelito.taxiweb.service.ReportesTaxistasService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:reportes;MODE=MySQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE")
@AutoConfigureMockMvc
@Transactional
class ReportesTaxistasTest {
    @Autowired ReportesTaxistasService reportes;
    @Autowired JdbcTemplate db;
    @Autowired MockMvc mvc;

    @Test
    void sinActividadRealMuestraCeroSinPorcentajesInventados() {
        var r = reportes.consultar(LocalDate.of(2026,11,15));
        assertThat(r.servicios()).isZero();
        assertThat(r.calificacion()).isNull();
        assertThat(r.dias()).hasSize(14).allSatisfy(d -> assertThat(d.cantidad()).isZero());
        assertThat(r.estados()).allSatisfy(e -> assertThat(e.porcentaje()).isZero());
        assertThat(r.destinos()).isEmpty();
    }

    @Test
    void calculaConteosValoracionesFechasYDestinosDesdeTablas() throws Exception {
        db.update("UPDATE usuarios SET correo='taxista@example.test' WHERE correo='maria.demo@iotelito.com'");
        db.update("UPDATE solicitudes_taxi SET cliente_uid='cliente-real' WHERE reserva_id=900001");
        var r = reportes.consultar(LocalDate.of(2026,11,15));
        assertThat(r.servicios()).isEqualTo(1);
        assertThat(r.finalizados()).isEqualTo(1);
        assertThat(r.calificacion()).isEqualTo(5.0);
        assertThat(r.valoraciones()).isEqualTo(1);
        assertThat(r.activos()).isEqualTo(1);
        assertThat(r.destinos()).hasSize(1);
        assertThat(r.destinos().get(0).nombre()).isEqualTo("LIM");
        assertThat(r.dias().stream().mapToLong(ReportesTaxistasService.Dia::cantidad).sum()).isEqualTo(1);
        db.update("UPDATE taxistas SET disponible=FALSE WHERE usuario_id=(SELECT id FROM usuarios WHERE correo='taxista@example.test')");
        var apagado = reportes.consultar(LocalDate.of(2026,11,15));
        assertThat(apagado.activos()).isZero();
        assertThat(apagado.inactivos()).isEqualTo(1);
        var respuesta = mvc.perform(get("/superadmin/reportes").with(user("admin@iotelito.com").roles("SUPERADMIN")))
                .andReturn().getResponse();
        assertThat(respuesta.getStatus()).isEqualTo(200);
        String html = respuesta.getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(html).doesNotContain("156 (87%)", "Tours turísticos", "+12% vs.", "Ingresos Estimados");
        java.nio.file.Files.writeString(java.nio.file.Path.of("target/reportes-preview.html"), html);
    }
}
