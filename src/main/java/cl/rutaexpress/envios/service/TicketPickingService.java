package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.dto.EventoEnvioKafka;
import cl.rutaexpress.envios.dto.PaginaTicketsPickingResponse;
import cl.rutaexpress.envios.dto.TicketPickingGeneradoPayload;
import cl.rutaexpress.envios.entity.EstadoEnvio;
import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.entity.ZonaPicking;
import cl.rutaexpress.envios.exception.TicketPickingEnvioCanceladoException;
import cl.rutaexpress.envios.exception.TicketPickingNoEncontradoException;
import cl.rutaexpress.envios.publisher.PublicadorKafkaEnvios;
import cl.rutaexpress.envios.repository.TicketPickingRepository;
import cl.rutaexpress.envios.service.NormalizadorCorreo;
import cl.rutaexpress.envios.security.PoliticaAcceso;
import cl.rutaexpress.envios.security.UsuarioActual;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class TicketPickingService {

    private final TicketPickingRepository ticketPickingRepository;
    private final PoliticaAcceso politicaAcceso;
    private final EnvioService envioService;
    private final PublicadorKafkaEnvios publicadorKafkaEnvios;

    public TicketPickingService(
            TicketPickingRepository ticketPickingRepository,
            PoliticaAcceso politicaAcceso,
            EnvioService envioService,
            PublicadorKafkaEnvios publicadorKafkaEnvios) {
        this.ticketPickingRepository = ticketPickingRepository;
        this.politicaAcceso = politicaAcceso;
        this.envioService = envioService;
        this.publicadorKafkaEnvios = publicadorKafkaEnvios;
    }

    @Transactional(readOnly = true)
    public PaginaTicketsPickingResponse listar(
            EstadoTicketPicking estado,
            ZonaPicking zona,
            int pagina,
            int tamano,
            UsuarioActual usuario) {
        politicaAcceso.validarPuedeConsultarBodega(usuario);
        PageRequest pageable = PageRequest.of(pagina, tamano, Sort.by("fechaCreacion", "id"));
        Page<TicketPicking> page = ticketPickingRepository.buscar(estado, zona, pageable);
        return PaginaTicketsPickingResponse.desde(page);
    }

    @Transactional
    public TicketPicking registrarGenerado(TicketPickingGeneradoPayload payload) {
        TicketPicking ticket = ticketPickingRepository.findByIdParaActualizar(payload.ticketId())
                .orElseThrow(() -> new TicketPickingNoEncontradoException(payload.ticketId()));

        if (!ticket.getEnvio().getId().equals(payload.envioId())
                || !ticket.getEnvio().getCodigoSeguimiento().equals(payload.codigoSeguimiento())) {
            throw new IllegalArgumentException(
                    "Los datos del envio no coinciden con el ticket: " + payload.ticketId());
        }

        ticket.marcarGenerado(LocalDateTime.now());
        return ticketPickingRepository.save(ticket);
    }

    @Transactional
    public TicketPicking preparar(Long id, UsuarioActual usuario) {
        politicaAcceso.validarPuedeGestionar(usuario);
        TicketPicking ticket = ticketPickingRepository.findByIdParaActualizar(id)
                .orElseThrow(() -> new TicketPickingNoEncontradoException(id));
        if (ticket.getEnvio().getEstado() == EstadoEnvio.CANCELADO) {
            throw new TicketPickingEnvioCanceladoException(id);
        }

        ticket.marcarPreparado(
                usuario.oid(),
                NormalizadorCorreo.normalizarOpcional(usuario.email()),
                LocalDateTime.now());
        TicketPicking guardado = ticketPickingRepository.save(ticket);

        Map<String, Object> detalles = new LinkedHashMap<>();
        detalles.put("accion", "TICKET_PICKING_PREPARADO");
        detalles.put("ticketId", guardado.getId());
        detalles.put("zonaPicking", guardado.getZonaPicking() != null ? guardado.getZonaPicking().codigo() : null);
        detalles.put("preparadoPor", usuario.oid());

        String rol = (usuario.roles() != null && !usuario.roles().isEmpty())
                ? String.join(",", usuario.roles()) : null;

        EventoEnvioKafka evento = EventoEnvioKafka.deTransicion(
                guardado.getEnvio(),
                guardado.getEnvio().getEstado(),
                guardado.getEnvio().getEstado(),
                usuario.email(),
                rol,
                detalles
        );

        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publicadorKafkaEnvios.publicarEvento(evento);
                }
            });
        } else {
            publicadorKafkaEnvios.publicarEvento(evento);
        }

        return guardado;
    }

    @Transactional(readOnly = true)
    public TicketPicking regenerar(Long id, UsuarioActual usuario) {
        politicaAcceso.validarPuedeConsultarBodega(usuario);
        TicketPicking ticket = ticketPickingRepository.findById(id)
                .orElseThrow(() -> new TicketPickingNoEncontradoException(id));
        if (ticket.getEnvio().getEstado() == EstadoEnvio.CANCELADO) {
            throw new TicketPickingEnvioCanceladoException(id);
        }

        envioService.publicarTicketBodega(ticket.getEnvio(), ticket);
        return ticket;
    }
}
