package cl.rutaexpress.envios.dto;

import cl.rutaexpress.envios.entity.TicketPicking;
import org.springframework.data.domain.Page;

import java.util.List;

public record PaginaTicketsPickingResponse(
        List<TicketPickingResponse> contenido,
        int pagina,
        int tamano,
        long totalElementos,
        int totalPaginas
) {
    public static PaginaTicketsPickingResponse desde(Page<TicketPicking> page) {
        return new PaginaTicketsPickingResponse(
                page.getContent().stream().map(TicketPickingResponse::desde).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
