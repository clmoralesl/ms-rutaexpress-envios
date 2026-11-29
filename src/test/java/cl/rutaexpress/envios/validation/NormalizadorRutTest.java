package cl.rutaexpress.envios.validation;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NormalizadorRutTest {

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "12345678-5|12345678-5", "12.345.678-5|12345678-5", "'  12345678-5  '|12345678-5",
            "11223344-K|11223344-K", "11223344-k|11223344-K", "16.543.210-k|16543210-K",
            "19876543-0|19876543-0", "6-K|6-K", "1-9|1-9", "01234567-4|1234567-4",
            "01.234.567-4|1234567-4", "99999999-9|99999999-9"
    })
    void rutValidoSeNormaliza(String entrada, String esperado) {
        assertTrue(NormalizadorRut.esValido(entrada));
        assertEquals(esperado, NormalizadorRut.normalizar(entrada));
    }

    @ParameterizedTest(name = "{0} invalido")
    @ValueSource(strings = {
            "12345678-9", "76543210-K", "11223344-0", "123456789-2", "001234567-4", "123.456.789-2",
            "0-0", "00000000-0", "123456785", "12345678--5", "1.2345.678-5", "12 345 678-5",
            "1234567A-5", "12345678-X", "-5", "12345678-", ""
    })
    void rutInvalidoSeRechaza(String entrada) {
        assertFalse(NormalizadorRut.esValido(entrada));
        assertThrows(IllegalArgumentException.class, () -> NormalizadorRut.normalizar(entrada));
    }

    @org.junit.jupiter.api.Test
    void nuloNoEsValido() {
        assertFalse(NormalizadorRut.esValido(null));
    }
}
