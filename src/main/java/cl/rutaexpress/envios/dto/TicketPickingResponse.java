package cl.rutaexpress.envios.dto;

import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;

import java.time.LocalDateTime;

public record TicketPickingResponse(
        Long id,
        Long envioId,
        String codigoSeguimiento,
        String zonaPicking,
        EstadoTicketPicking estado,
        String comunaDestino,
        LocalDateTime fechaCreacion,
        LocalDateTime fechaGeneracion,
        LocalDateTime fechaPreparacion,
        String preparadoPorEmail
) {
    public static TicketPickingResponse desde(TicketPicking t) {
        return new TicketPickingResponse(
                t.getId(),
                t.getEnvio() != null ? t.getEnvio().getId() : null,
                t.getEnvio() != null ? t.getEnvio().getCodigoSeguimiento() : null,
                t.getZonaPicking() != null ? t.getZonaPicking().codigo() : null,
                t.getEstado(),
                (t.getEnvio() != null && t.getEnvio().getComunaDestino() != null)
                        ? t.getEnvio().getComunaDestino().getNombre() : null,
                t.getFechaCreacion(),
                t.getFechaGeneracion(),
                t.getFechaPreparacion(),
                t.getPreparadoPorEmail()
        );
    }
}
