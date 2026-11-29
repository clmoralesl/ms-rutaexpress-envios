package cl.rutaexpress.envios;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.dto.TicketPickingGeneradoPayload;
import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.exception.TicketPickingEstadoInvalidoException;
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

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest
class TicketPickingConcurrenciaTest {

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
        return ticketPickingRepository.findById(t.getId()).orElseThrow();
    }

    @Test
    @DisplayName("B10: dos preparaciones simultaneas: una exitosa y una 409")
    void dosPreparacionesSimultaneas() throws Exception {
        Long id = ticketEn(EstadoTicketPicking.GENERADO).getId();
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        Callable<String> tarea = () -> {
            salida.await();
            try {
                ticketPickingService.preparar(id, UsuariosPrueba.despachador());
                return "OK";
            } catch (TicketPickingEstadoInvalidoException e) {
                return "409";
            }
        };
        Future<String> a = pool.submit(tarea);
        Future<String> b = pool.submit(tarea);
        salida.countDown();
        List<String> resultados = List.of(a.get(10, TimeUnit.SECONDS), b.get(10, TimeUnit.SECONDS));
        pool.shutdown();
        assertEquals(1, Collections.frequency(resultados, "OK"));
        assertEquals(1, Collections.frequency(resultados, "409"));
        verify(publicadorKafkaEnvios, times(1)).publicarEvento(argThat(e -> "TICKET_PICKING_PREPARADO".equals(e.detalles().get("accion"))));
    }
}
