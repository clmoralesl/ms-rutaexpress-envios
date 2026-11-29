package cl.rutaexpress.envios.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class RutChilenoValidator implements ConstraintValidator<RutChileno, String> {

    @Override
    public boolean isValid(String valor, ConstraintValidatorContext contexto) {
        // Nulo o en blanco lo reporta @NotBlank (D5): evita dos mensajes para el mismo campo.
        if (valor == null || valor.isBlank()) {
            return true;
        }
        return NormalizadorRut.esValido(valor);
    }
}
