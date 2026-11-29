package cl.rutaexpress.envios.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class NormalizadorTextoLibreTest {

    @Test
    void colapsaEspacios() {
        assertEquals("caja rota en mes\u00F3n", NormalizadorTextoLibre.normalizar("  caja\n\trota   en meso\u0301n "));
    }

    @Test
    void soloEspaciosEsNulo() {
        assertNull(NormalizadorTextoLibre.normalizar(" \n\t "));
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b", "a\u202Eb", "a\u200Bb", "a\u007Fb"})
    void detectaNoPermitidos(String t) {
        assertTrue(NormalizadorTextoLibre.contieneNoPermitidos(t));
    }

    @Test
    void saltoDeLineaNoEsNoPermitido() {
        assertFalse(NormalizadorTextoLibre.contieneNoPermitidos("linea 1\nlinea 2"));
    }
}
