package cl.rutaexpress.envios.controller;

import cl.rutaexpress.envios.dto.PaginaTicketsPickingResponse;
import cl.rutaexpress.envios.dto.TicketPickingResponse;
import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.entity.ZonaPicking;
import cl.rutaexpress.envios.exception.ParametroInvalidoException;
import cl.rutaexpress.envios.security.UsuarioActual;
import cl.rutaexpress.envios.service.TicketPickingService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/envios/tickets-picking")
public class TicketPickingController {

    private final TicketPickingService ticketPickingService;

    public TicketPickingController(TicketPickingService ticketPickingService) {
        this.ticketPickingService = ticketPickingService;
    }

    @GetMapping
    public ResponseEntity<PaginaTicketsPickingResponse> listar(
            @RequestParam(required = false) EstadoTicketPicking estado,
            @RequestParam(required = false) ZonaPicking zona,
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamano,
            UsuarioActual usuario) {

        if (pagina < 0) {
            throw new ParametroInvalidoException("La pagina no puede ser negativa");
        }
        if (tamano < 1 || tamano > 100) {
            throw new ParametroInvalidoException("El tamano debe estar entre 1 y 100");
        }

        PaginaTicketsPickingResponse respuesta = ticketPickingService.listar(estado, zona, pagina, tamano, usuario);
        return ResponseEntity.ok(respuesta);
    }

    @PostMapping("/{id}/preparacion")
    public ResponseEntity<TicketPickingResponse> preparar(
            @PathVariable Long id,
            UsuarioActual usuario) {

        TicketPicking ticket = ticketPickingService.preparar(id, usuario);
        return ResponseEntity.ok(TicketPickingResponse.desde(ticket));
    }

    @PostMapping("/{id}/regeneracion")
    public ResponseEntity<TicketPickingResponse> regenerar(
            @PathVariable Long id,
            UsuarioActual usuario) {

        TicketPicking ticket = ticketPickingService.regenerar(id, usuario);
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(TicketPickingResponse.desde(ticket));
    }
}
