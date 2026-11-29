package cl.rutaexpress.envios.consumer;

import cl.rutaexpress.envios.dto.MensajeEnvelope;
import cl.rutaexpress.envios.dto.TicketPickingGeneradoPayload;
import cl.rutaexpress.envios.service.TicketPickingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ConsumidorTicketsGeneradosTest {

    @Mock
    private TicketPickingService ticketPickingService;

    private ObjectMapper objectMapper;
    private ConsumidorTicketsGenerados consumidor;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        consumidor = new ConsumidorTicketsGenerados(ticketPickingService, objectMapper);
    }

    @Test
    @DisplayName("Mensaje JSON valido procesa y llama registrarGenerado")
    void mensajeValidoLlamaServicio() throws Exception {
        TicketPickingGeneradoPayload payload = new TicketPickingGeneradoPayload(10L, 1L, "RTX-12345678", "ZONA-METRO");
        MensajeEnvelope<TicketPickingGeneradoPayload> envelope = MensajeEnvelope.de("TICKET_PICKING_GENERADO", payload);
        byte[] body = objectMapper.writeValueAsBytes(envelope);
        Message message = new Message(body, new MessageProperties());

        consumidor.recibir(message);

        verify(ticketPickingService).registrarGenerado(payload);
    }

    @Test
    @DisplayName("B8: cuerpo con JSON invalido lanza AmqpRejectAndDontRequeueException")
    void jsonInvalidoEsPermanente() {
        byte[] body = "{no-json".getBytes(StandardCharsets.UTF_8);
        Message message = new Message(body, new MessageProperties());

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumidor.recibir(message));
        verify(ticketPickingService, never()).registrarGenerado(any());
    }

    @Test
    @DisplayName("B8: cuerpo con datos nulos lanza AmqpRejectAndDontRequeueException")
    void datosNulosEsPermanente() {
        byte[] body = "{\"tipo\":\"TICKET_PICKING_GENERADO\",\"datos\":null}".getBytes(StandardCharsets.UTF_8);
        Message message = new Message(body, new MessageProperties());

        assertThrows(AmqpRejectAndDontRequeueException.class, () -> consumidor.recibir(message));
        verify(ticketPickingService, never()).registrarGenerado(any());
    }
}
