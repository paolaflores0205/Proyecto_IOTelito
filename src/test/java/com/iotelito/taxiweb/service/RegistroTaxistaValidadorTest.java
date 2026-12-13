package com.iotelito.taxiweb.service;

import com.iotelito.taxiweb.dto.TaxistaRegistroForm;
import com.iotelito.taxiweb.model.TipoDocumento;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RegistroTaxistaValidadorTest {

    private static final LocalDate HOY = LocalDate.of(2026, 11, 23);

    @Test
    void placaSinGuionSeNormalizaSinAceptarFormatosInvalidos() {
        TaxistaRegistroForm form = valido();
        form.setPlacaVehiculo("abc123");
        assertThat(errores(form)).doesNotContainKey("placaVehiculo");
        assertThat(RegistroTaxistaValidador.normalizarPlaca("abc123")).isEqualTo("ABC-123");
        assertThat(RegistroTaxistaValidador.normalizarPlaca(" ABC-123 ")).isEqualTo("ABC-123");
        form.setPlacaVehiculo("ABC12X");
        assertThat(errores(form)).containsKey("placaVehiculo");
    }

    @Test
    void domicilioRechazaBasuraSinExcluirDireccionesSinNumero() {
        TaxistaRegistroForm form = valido();
        for (String direccion : new String[]{"adsjslsld", "123456789", "!!!!!!!!!!", "aaaa aaaaa", "Av. <script>"}) {
            form.setDomicilio(direccion);
            assertThat(errores(form)).as(direccion).containsKey("domicilio");
        }
        for (String direccion : new String[]{"Av. Larco 123", "Comunidad Santa Rosa S/N",
                "Mz. A Lt. 5", "Jr. Los Olivos #123", "Santa Rosa, sector norte"}) {
            form.setDomicilio(direccion);
            assertThat(errores(form)).as(direccion).doesNotContainKey("domicilio");
        }
    }

    static TaxistaRegistroForm valido() {
        TaxistaRegistroForm f = new TaxistaRegistroForm();
        f.setNombres("José Luis");
        f.setApellidos("Pérez Ñahui");
        f.setTipoDocumento(TipoDocumento.DNI);
        f.setNumeroDocumento("71234567");
        f.setFechaNacimiento(LocalDate.of(1990, 5, 10));
        f.setTelefono("912345678");
        f.setCorreo("jose@gmail.com");
        f.setDomicilio("Av. Universitaria 1801");
        f.setNumeroLicencia("q12345678");
        f.setCategoriaLicencia("A-IIb");
        f.setFechaVencimientoLicencia(HOY);
        f.setMarcaVehiculo("Toyota");
        f.setModeloVehiculo("Yaris");
        f.setAnioVehiculo(1998);
        f.setColorVehiculo("Plata");
        f.setPlacaVehiculo("abc-123");
        f.setAceptaTerminos(true);
        return f;
    }

    private static Map<String, String> errores(TaxistaRegistroForm f) {
        return RegistroTaxistaValidador.validar(f, HOY);
    }

    @Test
    void formularioCorrectoNoTieneErrores() {
        assertThat(errores(valido())).isEmpty();
    }

    @Test
    void dniExigeOchoDigitosYPasaporteAceptaLetras() {
        TaxistaRegistroForm f = valido();
        f.setNumeroDocumento("7123456");
        assertThat(errores(f)).containsKey("numeroDocumento");
        f.setNumeroDocumento("A1234567");
        assertThat(errores(f)).containsKey("numeroDocumento");
        f.setTipoDocumento(TipoDocumento.PASAPORTE);
        assertThat(errores(f)).doesNotContainKey("numeroDocumento");
        f.setTipoDocumento(TipoDocumento.CARNET_EXTRANJERIA);
        assertThat(errores(f)).containsKey("numeroDocumento");
    }

    @Test
    void nacimientoNoFuturoYMayorDeEdad() {
        TaxistaRegistroForm f = valido();
        f.setFechaNacimiento(HOY.plusDays(1));
        assertThat(errores(f)).containsEntry("fechaNacimiento", "La fecha de nacimiento no puede ser futura.");
        f.setFechaNacimiento(HOY.minusYears(18).plusDays(1));
        assertThat(errores(f)).containsEntry("fechaNacimiento", "Debes ser mayor de 18 años.");
        f.setFechaNacimiento(HOY.minusYears(18));
        assertThat(errores(f)).doesNotContainKey("fechaNacimiento");
    }

    @Test
    void licenciaVencidaSeRechaza() {
        TaxistaRegistroForm f = valido();
        f.setFechaVencimientoLicencia(HOY.minusDays(1));
        assertThat(errores(f)).containsKey("fechaVencimientoLicencia");
        f.setFechaVencimientoLicencia(LocalDate.of(5000, 1, 1));
        assertThat(errores(f)).containsKey("fechaVencimientoLicencia");
        f.setFechaVencimientoLicencia(HOY.plusYears(15));
        assertThat(errores(f)).doesNotContainKey("fechaVencimientoLicencia");
        f.setFechaVencimientoLicencia(HOY.plusYears(15).plusDays(1));
        assertThat(errores(f)).containsKey("fechaVencimientoLicencia");
        f.setFechaVencimientoLicencia(null);
        assertThat(errores(f)).containsKey("fechaVencimientoLicencia");
    }

    @Test
    void telefonoPlacaLicenciaYCategoria() {
        TaxistaRegistroForm f = valido();
        f.setTelefono("12345678");
        f.setPlacaVehiculo("ABC12X");
        f.setNumeroLicencia("12345678");
        f.setCategoriaLicencia("B");
        assertThat(errores(f)).containsKeys("telefono", "placaVehiculo", "numeroLicencia", "categoriaLicencia");
        f.setTelefono("012345678");
        assertThat(errores(f)).doesNotContainKey("telefono");
        f.setTelefono("+51 987 654 321");
        assertThat(errores(f)).doesNotContainKey("telefono");
        assertThat(RegistroTaxistaValidador.normalizarTelefono("+51 987-654-321")).isEqualTo("987654321");
        assertThat(RegistroTaxistaValidador.normalizarTelefono("987 654 321")).isEqualTo("987654321");
    }

    @Test
    void anioDelVehiculoSoloRechazaValoresImposibles() {
        TaxistaRegistroForm f = valido();
        f.setAnioVehiculo(1950);
        assertThat(errores(f)).doesNotContainKey("anioVehiculo");
        f.setAnioVehiculo(2027);
        assertThat(errores(f)).doesNotContainKey("anioVehiculo");
        for (Integer malo : new Integer[]{0, 1949, 2028, null}) {
            f.setAnioVehiculo(malo);
            assertThat(errores(f)).containsKey("anioVehiculo");
        }
    }

    @Test
    void nombresSoloLetrasYTerminosObligatorios() {
        TaxistaRegistroForm f = valido();
        f.setNombres("Juan123");
        f.setApellidos("X");
        f.setAceptaTerminos(false);
        assertThat(errores(f)).containsKeys("nombres", "apellidos", "aceptaTerminos");
    }
}
