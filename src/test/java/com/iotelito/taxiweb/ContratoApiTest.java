package com.iotelito.taxiweb;

import com.iotelito.taxiweb.api.TaxiApiController;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.yaml.snakeyaml.Yaml;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

import static org.assertj.core.api.Assertions.assertThat;

class ContratoApiTest {
    @Test
    @SuppressWarnings("unchecked")
    void cadaOperacionDelControladorEstaEnElContratoSinRutasInventadas() throws Exception {
        Map<String, Object> contrato;
        try (var archivo = Files.newInputStream(Path.of("docs/api-taxis-v1.yaml"))) {
            contrato = new Yaml().load(archivo);
        }
        assertThat(contrato.get("openapi")).isEqualTo("3.0.3");
        Map<String, Map<String, Object>> paths = (Map<String, Map<String, Object>>) contrato.get("paths");
        Set<String> esperados = new HashSet<>();
        for (var metodo : TaxiApiController.class.getDeclaredMethods()) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(metodo, RequestMapping.class);
            if (mapping == null) continue;
            for (String ruta : mapping.value()) for (var verbo : mapping.method()) {
                String nombre = verbo.name().toLowerCase(java.util.Locale.ROOT);
                assertThat(paths).containsKey(ruta);
                assertThat(paths.get(ruta)).containsKey(nombre);
                esperados.add(nombre + " " + ruta);
            }
        }
        Set<String> documentados = new HashSet<>();
        paths.forEach((ruta, operaciones) -> operaciones.keySet().stream()
                .filter(Set.of("get", "post", "put", "patch", "delete")::contains)
                .forEach(verbo -> documentados.add(verbo + " " + ruta)));
        assertThat(documentados).isEqualTo(esperados);
    }
}
