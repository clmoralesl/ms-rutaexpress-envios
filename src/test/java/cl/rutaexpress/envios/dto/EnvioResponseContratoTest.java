package cl.rutaexpress.envios.dto;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertTrue;

class EnvioResponseContratoTest {

    @ParameterizedTest
    @ValueSource(classes = {EnvioResponse.class, DetallePreregistroResponse.class})
    void noExponeDestinatarioEmail(Class<?> dto) {
        assertTrue(Arrays.stream(dto.getRecordComponents()).noneMatch(c -> c.getName().equals("destinatarioEmail")));
    }
}
