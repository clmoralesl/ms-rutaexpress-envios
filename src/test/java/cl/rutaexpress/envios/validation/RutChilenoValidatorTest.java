package cl.rutaexpress.envios.validation;

import cl.rutaexpress.envios.TestEnvioFactory;
import cl.rutaexpress.envios.dto.CrearEnvioRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RutChilenoValidatorTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private final RutChilenoValidator rutValidator = new RutChilenoValidator();

    private Set<String> mensajes(CrearEnvioRequest r, String campo) {
        return validator.validate(r).stream()
                .filter(v -> v.getPropertyPath().toString().equals(campo))
                .map(ConstraintViolation::getMessage)
                .collect(Collectors.toSet());
    }

    @Test
    void nuloYBlancoSeDelegaANotBlank() {
        assertTrue(rutValidator.isValid(null, null));
        assertTrue(rutValidator.isValid("", null));
        assertTrue(rutValidator.isValid("   ", null));
    }

    @Test
    void blancoSoloReportaObligatorio() {
        var r = TestEnvioFactory.crearRequestValido("   ", "11111111-1", new BigDecimal("1.00"));
        assertEquals(Set.of("El RUT del remitente es obligatorio"), mensajes(r, "rutRemitente"));
    }

    @Test
    void dtoConRutInvalidoReportaCampo() {
        var r = TestEnvioFactory.crearRequestValido("11111111-1", "12345678-9", new BigDecimal("1.00"));
        assertEquals(Set.of("El RUT del destinatario no es válido"), mensajes(r, "rutDestinatario"));
        assertTrue(mensajes(r, "rutRemitente").isEmpty());
    }
}
