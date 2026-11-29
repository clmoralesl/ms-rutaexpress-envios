package cl.rutaexpress.envios.exception;

public class TicketPickingNoEncontradoException extends RuntimeException {

    private final Long ticketId;

    public TicketPickingNoEncontradoException(Long ticketId) {
        super("Ticket de picking no encontrado con id " + ticketId);
        this.ticketId = ticketId;
    }

    public Long getTicketId() {
        return ticketId;
    }
}
