package cl.rutaexpress.envios.exception;

public class TicketPickingEnvioCanceladoException extends RuntimeException {

    public static final String CODIGO = "ENVIO_CANCELADO";

    public TicketPickingEnvioCanceladoException(Long ticketId) {
        super("El ticket " + ticketId + " pertenece a un envio cancelado");
    }
}
