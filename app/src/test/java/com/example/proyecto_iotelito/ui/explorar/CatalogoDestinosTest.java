package com.example.proyecto_iotelito.ui.explorar;

import com.example.proyecto_iotelito.data.SampleData;
import com.example.proyecto_iotelito.model.Hotel;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CatalogoDestinosTest {

    @Test
    public void explorarIncluyeCiudadesYZonasSinHotelesIndividuales() {
        List<CatalogoDestinos.DestinoOpcion> todas = CatalogoDestinos.construirOpciones(SampleData.HOTELS);

        assertTrue(todas.stream().anyMatch(o -> o.titulo.equals("Arequipa")
                && o.subtitulo.equals("Ciudad de Arequipa, Perú")));
        assertTrue(todas.stream().anyMatch(o -> o.titulo.equals("Cusco")
                && o.subtitulo.equals("Ciudad de Cusco, Perú")));
        assertTrue(todas.stream().anyMatch(o -> o.titulo.equals("Miraflores")
                && o.subtitulo.equals("Zona en Lima, Perú")));
        assertFalse(todas.stream().anyMatch(o -> o.titulo.equals("Casa Andina Premium")));

        List<CatalogoDestinos.DestinoOpcion> busqAre = CatalogoDestinos.filtrar(todas, "are");
        assertTrue(busqAre.stream().anyMatch(o -> o.valorSeleccionado.equals("Arequipa, Perú")));
        assertFalse(busqAre.stream().anyMatch(o -> o.titulo.equals("Casa Andina Premium")));
    }

    @Test
    public void todosLosHotelesSoloIncluyeCiudades() {
        List<CatalogoDestinos.DestinoOpcion> ciudades = CatalogoDestinos.construirSoloCiudades(SampleData.HOTELS);

        assertTrue(ciudades.stream().allMatch(o -> o.tipo == CatalogoDestinos.Tipo.CIUDAD));
        assertTrue(ciudades.stream().anyMatch(o -> o.titulo.equals("Arequipa")
                && o.subtitulo.equals("Ciudad de Arequipa, Perú")));
        assertFalse(ciudades.stream().anyMatch(o -> o.titulo.equals("Miraflores")));
        assertFalse(ciudades.stream().anyMatch(o -> o.titulo.equals("Casa Andina Premium")));
    }

    @Test
    public void coincideConDestinoSoportaCiudadesYDistritos() {
        Hotel arequipa = SampleData.findById(3);   // Casa Andina Premium (Arequipa)
        Hotel cusco = SampleData.findById(2);      // Palacio del Inka (Cusco)
        Hotel miraflores = SampleData.findById(1); // Hotel Miraflores Park (Miraflores, Lima)
        Hotel barranco = SampleData.findById(5);   // Barranco Art Boutique (Barranco, Lima)

        assertTrue(CatalogoDestinos.coincideConDestino(arequipa, "Arequipa, Perú"));
        assertTrue(CatalogoDestinos.coincideConDestino(arequipa, "Ciudad de Arequipa, Perú"));
        assertFalse(CatalogoDestinos.coincideConDestino(cusco, "Arequipa, Perú"));

        assertTrue(CatalogoDestinos.coincideConDestino(cusco, "Cusco, Perú"));
        assertTrue(CatalogoDestinos.coincideConDestino(miraflores, "Lima, Perú"));
        assertTrue(CatalogoDestinos.coincideConDestino(barranco, "Lima, Perú"));

        assertTrue(CatalogoDestinos.coincideConDestino(miraflores, "Miraflores, Lima"));
        assertFalse(CatalogoDestinos.coincideConDestino(barranco, "Miraflores, Lima"));
    }
}
