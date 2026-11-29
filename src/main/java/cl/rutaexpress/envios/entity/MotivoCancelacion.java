package cl.rutaexpress.envios.entity;

import java.util.Arrays;
import java.util.Optional;

public enum MotivoCancelacion {
    CLIENTE_DESISTE, DATOS_INCORRECTOS, PAQUETE_NO_ADMITIDO, NO_PRESENTADO_EN_SUCURSAL, DIRECCION_INVALIDA, OTRO;

    public static Optional<MotivoCancelacion> desde(String codigo) {
        if (codigo == null) return Optional.empty();
        return Arrays.stream(values()).filter(m -> m.name().equals(codigo)).findFirst();
    }
}
