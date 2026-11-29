package cl.rutaexpress.envios.exception;

import cl.rutaexpress.envios.entity.EstadoTicketPicking;

public class TicketPickingEstadoInvalidoException extends RuntimeException {

    private final Long ticketId;
    private final EstadoTicketPicking estado;

    public TicketPickingEstadoInvalidoException(Long ticketId, EstadoTicketPicking estado) {
        super("El ticket de picking " + ticketId + " se encuentra en estado " + estado + " y no puede ser preparado");
        this.ticketId = ticketId;
        this.estado = estado;
    }

    public Long getTicketId() {
        return ticketId;
    }

    public EstadoTicketPicking getEstado() {
        return estado;
    }
}
