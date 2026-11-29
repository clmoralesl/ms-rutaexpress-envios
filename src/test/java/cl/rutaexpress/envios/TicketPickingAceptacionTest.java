package cl.rutaexpress.envios;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.config.RabbitMQConfig;
import cl.rutaexpress.envios.dto.MensajeEnvelope;
import cl.rutaexpress.envios.dto.TicketBodegaPayload;
import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.entity.ZonaPicking;
import cl.rutaexpress.envios.entity.ZonaPickingRegion;
import cl.rutaexpress.envios.publisher.PublicadorKafkaEnvios;
import cl.rutaexpress.envios.publisher.PublicadorRabbitMQ;
import cl.rutaexpress.envios.repository.ComunaRepository;
import cl.rutaexpress.envios.repository.EnvioRepository;
import cl.rutaexpress.envios.repository.TicketPickingRepository;
import cl.rutaexpress.envios.repository.ZonaPickingRegionRepository;
import cl.rutaexpress.envios.service.EnvioService;
import cl.rutaexpress.envios.testutil.UsuariosPrueba;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class TicketPickingAceptacionTest {

    @Autowired
    private EnvioService envioService;

    @Autowired
    private EnvioRepository envioRepository;

    @Autowired
    private ComunaRepository comunaRepository;

    @Autowired
    private TicketPickingRepository ticketPickingRepository;

    @Autowired
    private ZonaPickingRegionRepository zonaPickingRegionRepository;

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

    @Test
    @DisplayName("B2: un ticket PENDIENTE por aceptacion, con zona segun la region de destino")
    void zonaSegunRegion() {
        Long metro = TestEnvioFactory.persistirPreregistrado(envioRepository, comunaRepository, 5L, 13101);
        Long sur = TestEnvioFactory.persistirPreregistrado(envioRepository, comunaRepository, 5L, 8101);
        when(catalogoClient.cotizar(any())).thenReturn(TestEnvioFactory.cotizacion(5L, 1L, 6000L));

        envioService.aceptar(metro, TestEnvioFactory.aceptacionValida(), UsuariosPrueba.despachador());
        envioService.aceptar(sur, TestEnvioFactory.aceptacionValida(), UsuariosPrueba.despachador());

        TicketPicking tMetro = ticketPickingRepository.findByEnvioId(metro).orElseThrow();
        TicketPicking tSur = ticketPickingRepository.findByEnvioId(sur).orElseThrow();
        assertEquals(1, ticketPickingRepository.countByEnvioId(metro));
        assertEquals(EstadoTicketPicking.PENDIENTE, tMetro.getEstado());
        assertEquals(ZonaPicking.ZONA_METRO, tMetro.getZonaPicking());
        assertEquals(ZonaPicking.ZONA_SUR, tSur.getZonaPicking());
    }

    @Test
    @DisplayName("B3: region sin zona usa ZONA-GENERAL y la aceptacion no falla")
    void regionSinZonaUsaGeneral() {
        ZonaPickingRegion fila = zonaPickingRegionRepository.findById(13).orElseThrow();
        zonaPickingRegionRepository.deleteById(13);
        try {
            Long id = TestEnvioFactory.persistirPreregistrado(envioRepository, comunaRepository, 5L, 13101);
            when(catalogoClient.cotizar(any())).thenReturn(TestEnvioFactory.cotizacion(5L, 1L, 6000L));
            envioService.aceptar(id, TestEnvioFactory.aceptacionValida(), UsuariosPrueba.despachador());
            assertEquals(ZonaPicking.ZONA_GENERAL, ticketPickingRepository.findByEnvioId(id).orElseThrow().getZonaPicking());
        } finally {
            zonaPickingRegionRepository.save(fila);
        }
    }

    @Test
    @DisplayName("B4: el mensaje de bodega lleva ticketId y zonaPicking")
    void payloadIncluyeTicketYZona() {
        Long id = TestEnvioFactory.persistirPreregistrado(envioRepository, comunaRepository, 5L, 8101);
        when(catalogoClient.cotizar(any())).thenReturn(TestEnvioFactory.cotizacion(5L, 1L, 6000L));
        envioService.aceptar(id, TestEnvioFactory.aceptacionValida(), UsuariosPrueba.despachador());

        @SuppressWarnings("rawtypes")
        ArgumentCaptor<MensajeEnvelope> captor = ArgumentCaptor.forClass(MensajeEnvelope.class);
        verify(publicadorRabbitMQ, atLeastOnce()).publicar(eq(RabbitMQConfig.EXCHANGE_DIRECT), eq(RabbitMQConfig.ROUTING_KEY_WAREHOUSE), captor.capture());
        TicketBodegaPayload datos = (TicketBodegaPayload) captor.getValue().datos();
        assertEquals(ticketPickingRepository.findByEnvioId(id).orElseThrow().getId(), datos.ticketId());
        assertEquals("ZONA-SUR", datos.zonaPicking());
    }
}
