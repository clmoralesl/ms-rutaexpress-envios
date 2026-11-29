package cl.rutaexpress.envios.exception;

public class CancelacionRequiereEndpointException extends RuntimeException {

    public CancelacionRequiereEndpointException() {
        super("La cancelacion se registra con POST /api/envios/{id}/cancelacion");
    }
}
