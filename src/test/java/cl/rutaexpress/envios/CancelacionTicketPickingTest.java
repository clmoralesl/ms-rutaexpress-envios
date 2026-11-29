package cl.rutaexpress.envios;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.dto.CancelarEnvioRequest;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.exception.TicketPickingEnvioCanceladoException;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest
class CancelacionTicketPickingTest {

    @Autowired
    private EnvioService envioService;

    @Autowired
    private TicketPickingService ticketPickingService;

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
        ticketPickingRepository.deleteAll();
        envioRepository.deleteAll();
    }

    @Test
    @DisplayName("C21: ticket de envio cancelado se oculta y no se prepara")
    void ticketDeEnvioCanceladoSeOcultaYNoSePrepara() {
        Long id = TestEnvioFactory.persistirPreregistrado(envioRepository, comunaRepository, 2L);
        when(catalogoClient.cotizar(any())).thenReturn(TestEnvioFactory.cotizacion(2L, 1L, 6000L));
        envioService.aceptar(id, TestEnvioFactory.aceptacionValida(), UsuariosPrueba.despachador());
        TicketPicking t = ticketPickingRepository.findByEnvioId(id).orElseThrow();
        t.marcarGenerado(LocalDateTime.now());
        ticketPickingRepository.save(t);
        assertEquals(1, ticketPickingRepository.buscar(null, null, PageRequest.of(0, 20)).getTotalElements());

        envioService.cancelar(id, new CancelarEnvioRequest("CLIENTE_DESISTE", null), UsuariosPrueba.despachador());

        Page<TicketPicking> p = ticketPickingRepository.buscar(null, null, PageRequest.of(0, 20));
        assertEquals(0, p.getTotalElements());
        assertTrue(p.getContent().isEmpty());
        assertThrows(TicketPickingEnvioCanceladoException.class,
                () -> ticketPickingService.preparar(t.getId(), UsuariosPrueba.despachador()));
        assertThrows(TicketPickingEnvioCanceladoException.class,
                () -> ticketPickingService.regenerar(t.getId(), UsuariosPrueba.despachador()));
    }
}
