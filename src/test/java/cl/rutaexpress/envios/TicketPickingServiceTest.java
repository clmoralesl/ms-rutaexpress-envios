package cl.rutaexpress.envios;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.dto.EventoEnvioKafka;
import cl.rutaexpress.envios.dto.TicketPickingGeneradoPayload;
import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.exception.AccesoDenegadoException;
import cl.rutaexpress.envios.exception.TicketPickingEstadoInvalidoException;
import cl.rutaexpress.envios.exception.TicketPickingNoEncontradoException;
import cl.rutaexpress.envios.publisher.PublicadorKafkaEnvios;
import cl.rutaexpress.envios.publisher.PublicadorRabbitMQ;
import cl.rutaexpress.envios.repository.ComunaRepository;
import cl.rutaexpress.envios.repository.EnvioRepository;
import cl.rutaexpress.envios.repository.TicketPickingRepository;
import cl.rutaexpress.envios.service.EnvioService;
import cl.rutaexpress.envios.service.TicketPickingService;
import cl.rutaexpress.envios.testutil.UsuariosPrueba;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import cl.rutaexpress.envios.config.RabbitMQConfig;
import cl.rutaexpress.envios.dto.MensajeEnvelope;
import cl.rutaexpress.envios.dto.TicketBodegaPayload;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class TicketPickingServiceTest {

    @Autowired
    private TicketPickingService ticketPickingService;

    @Autowired
    private EnvioService envioService;

    @Autowired
    private EnvioRepository envioRepository;

    @Autowired
    private ComunaRepository comunaRepository;

    @Autowired
    private TicketPickingRepository ticketPickingRepository;

    @MockBean
    private CatalogoClient catalogoClient;

    @MockBean
    private PublicadorRabbitMQ publicadorRabbitMQ;

    @MockBean
    private PublicadorKafkaEnvios publicadorKafkaEnvios;

    @BeforeEach
    @AfterEach
    void limpiar() {
        envioRepository.deleteAll();
    }

    private TicketPicking ticketEn(EstadoTicketPicking estadoDeseado) {
        Long id = TestEnvioFactory.persistirPreregistrado(envioRepository, comunaRepository, 5L, 13101);
        when(catalogoClient.cotizar(any())).thenReturn(TestEnvioFactory.cotizacion(5L, 1L, 6000L));
        envioService.aceptar(id, TestEnvioFactory.aceptacionValida(), UsuariosPrueba.despachador());
        TicketPicking t = ticketPickingRepository.findByEnvioId(id).orElseThrow();
        if (estadoDeseado == EstadoTicketPicking.PENDIENTE) {
            return t;
        }
        TicketPickingGeneradoPayload evento = new TicketPickingGeneradoPayload(
                t.getId(), t.getEnvio().getId(), t.getEnvio().getCodigoSeguimiento(), "ZONA-METRO");
        ticketPickingService.registrarGenerado(evento);
        TicketPicking gen = ticketPickingRepository.findById(t.getId()).orElseThrow();
        if (estadoDeseado == EstadoTicketPicking.GENERADO) {
            return gen;
        }
        ticketPickingService.preparar(gen.getId(), UsuariosPrueba.despachador());
        return ticketPickingRepository.findById(t.getId()).orElseThrow();
    }

    @Test
    @DisplayName("B5: el evento generado repetido no cambia estado ni fecha")
    void generadoEsIdempotente() {
        TicketPicking t = ticketEn(EstadoTicketPicking.PENDIENTE);
        TicketPickingGeneradoPayload evento = new TicketPickingGeneradoPayload(t.getId(), t.getEnvio().getId(), t.getEnvio().getCodigoSeguimiento(), "ZONA-METRO");
        ticketPickingService.registrarGenerado(evento);
        LocalDateTime primera = ticketPickingRepository.findById(t.getId()).orElseThrow().getFechaGeneracion();

        ticketPickingService.registrarGenerado(evento);

        TicketPicking despues = ticketPickingRepository.findById(t.getId()).orElseThrow();
        assertEquals(EstadoTicketPicking.GENERADO, despues.getEstado());
        assertEquals(primera, despues.getFechaGeneracion());
        assertEquals(1, ticketPickingRepository.countByEnvioId(t.getEnvio().getId()));
    }

    @Test
    @DisplayName("B6: ticket inexistente o codigo distinto son errores permanentes")
    void generadoTicketInexistente() {
        assertThrows(TicketPickingNoEncontradoException.class,
                () -> ticketPickingService.registrarGenerado(new TicketPickingGeneradoPayload(999999L, 1L, "RE-X", "ZONA-METRO")));
        TicketPicking t = ticketEn(EstadoTicketPicking.PENDIENTE);
        assertThrows(IllegalArgumentException.class,
                () -> ticketPickingService.registrarGenerado(new TicketPickingGeneradoPayload(t.getId(), t.getEnvio().getId(), "OTRO-CODIGO", "ZONA-METRO")));
        assertEquals(EstadoTicketPicking.PENDIENTE, ticketPickingRepository.findById(t.getId()).orElseThrow().getEstado());
    }

    @Test
    @DisplayName("B9: preparar fuera de GENERADO responde 409; inexistente 404")
    void preparacionFueraDeGenerado() {
        TicketPicking pendiente = ticketEn(EstadoTicketPicking.PENDIENTE);
        assertThrows(TicketPickingEstadoInvalidoException.class, () -> ticketPickingService.preparar(pendiente.getId(), UsuariosPrueba.despachador()));
        TicketPicking preparado = ticketEn(EstadoTicketPicking.PREPARADO);
        assertThrows(TicketPickingEstadoInvalidoException.class, () -> ticketPickingService.preparar(preparado.getId(), UsuariosPrueba.despachador()));
        assertThrows(TicketPickingNoEncontradoException.class, () -> ticketPickingService.preparar(999999L, UsuariosPrueba.despachador()));
        assertThrows(AccesoDenegadoException.class, () -> ticketPickingService.preparar(pendiente.getId(), UsuariosPrueba.operador()));
    }

    @Test
    @DisplayName("B11: la preparacion registra quien y publica auditoria con la accion")
    void preparacionPublicaAuditoria() {
        TicketPicking t = ticketEn(EstadoTicketPicking.GENERADO);
        clearInvocations(publicadorKafkaEnvios);

        ticketPickingService.preparar(t.getId(), UsuariosPrueba.despachador());

        TicketPicking despues = ticketPickingRepository.findById(t.getId()).orElseThrow();
        assertEquals(EstadoTicketPicking.PREPARADO, despues.getEstado());
        assertEquals(UsuariosPrueba.despachador().oid(), despues.getPreparadoPorOid());
        ArgumentCaptor<EventoEnvioKafka> captor = ArgumentCaptor.forClass(EventoEnvioKafka.class);
        verify(publicadorKafkaEnvios).publicarEvento(captor.capture());
        assertEquals("TICKET_PICKING_PREPARADO", captor.getValue().detalles().get("accion"));
        assertEquals(t.getId(), ((Number) captor.getValue().detalles().get("ticketId")).longValue());
        assertEquals(captor.getValue().estadoAnterior(), captor.getValue().estadoNuevo());
    }

    @Test
    @DisplayName("D8: regenerar republica TICKET_BODEGA_GENERAR con ticketId y no cambia el estado")
    void regenerarNoCambiaEstadoYPublica() {
        TicketPicking t = ticketEn(EstadoTicketPicking.GENERADO);
        clearInvocations(publicadorRabbitMQ);
        ticketPickingService.regenerar(t.getId(), UsuariosPrueba.operador());
        ArgumentCaptor<MensajeEnvelope<?>> captor = ArgumentCaptor.forClass(MensajeEnvelope.class);
        verify(publicadorRabbitMQ).publicar(eq(RabbitMQConfig.EXCHANGE_DIRECT), eq(RabbitMQConfig.ROUTING_KEY_WAREHOUSE), captor.capture());
        assertEquals(t.getId(), ((TicketBodegaPayload) captor.getValue().datos()).ticketId());
        assertEquals(EstadoTicketPicking.GENERADO, ticketPickingRepository.findById(t.getId()).orElseThrow().getEstado());
    }
}
