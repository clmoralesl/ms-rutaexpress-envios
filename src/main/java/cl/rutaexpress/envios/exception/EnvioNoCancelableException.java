package cl.rutaexpress.envios.exception;

import cl.rutaexpress.envios.entity.EstadoEnvio;

public class EnvioNoCancelableException extends RuntimeException {

    public static final String CODIGO = "ENVIO_NO_CANCELABLE";

    public EnvioNoCancelableException(Long id, EstadoEnvio estado) {
        super("El envio " + id + " esta en estado " + estado + " y no se puede cancelar");
    }
}
