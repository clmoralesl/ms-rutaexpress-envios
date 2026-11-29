package cl.rutaexpress.envios.dto;

public record TicketPickingGeneradoPayload(
        Long ticketId,
        Long envioId,
        String codigoSeguimiento,
        String zonaPicking
) {
}
