package cl.rutaexpress.envios.consumer;

import cl.rutaexpress.envios.config.TopologiaTicketsConfig;
import cl.rutaexpress.envios.dto.MensajeEnvelope;
import cl.rutaexpress.envios.dto.TicketPickingGeneradoPayload;
import cl.rutaexpress.envios.service.TicketPickingService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class ConsumidorTicketsGenerados {

    private static final Logger log = LoggerFactory.getLogger(ConsumidorTicketsGenerados.class);

    private final TicketPickingService ticketPickingService;
    private final ObjectMapper objectMapper;

    public ConsumidorTicketsGenerados(TicketPickingService ticketPickingService, ObjectMapper objectMapper) {
        this.ticketPickingService = ticketPickingService;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = TopologiaTicketsConfig.COLA, containerFactory = "fabricaTicketsGenerados")
    public void recibir(Message message) {
        MensajeEnvelope<TicketPickingGeneradoPayload> envelope;
        try {
            envelope = objectMapper.readValue(message.getBody(), new TypeReference<MensajeEnvelope<TicketPickingGeneradoPayload>>() {});
        } catch (Exception e) {
            log.error("Mensaje JSON invalido recibido en cola {}: {}", TopologiaTicketsConfig.COLA, e.getMessage());
            throw new AmqpRejectAndDontRequeueException("JSON invalido en mensaje de ticket generado", e);
        }

        if (envelope == null || envelope.datos() == null || envelope.datos().ticketId() == null) {
            log.error("Mensaje con estructura invalida (envelope, datos o ticketId nulo) en cola {}", TopologiaTicketsConfig.COLA);
            throw new AmqpRejectAndDontRequeueException("Estructura de payload invalida");
        }

        TicketPickingGeneradoPayload datos = envelope.datos();
        log.info("Ticket generado recibido: eventoId={}, ticketId={}, codigoSeguimiento={}",
                envelope.eventoId(), datos.ticketId(), datos.codigoSeguimiento());

        ticketPickingService.registrarGenerado(datos);
    }
}
