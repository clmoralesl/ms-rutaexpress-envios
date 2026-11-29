package cl.rutaexpress.envios;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.publisher.PublicadorKafkaEnvios;
import cl.rutaexpress.envios.publisher.PublicadorRabbitMQ;
import cl.rutaexpress.envios.dto.TicketPickingGeneradoPayload;
import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.repository.ComunaRepository;
import cl.rutaexpress.envios.repository.EnvioRepository;
import cl.rutaexpress.envios.repository.TicketPickingRepository;
import cl.rutaexpress.envios.service.EnvioService;
import cl.rutaexpress.envios.service.TicketPickingService;
import cl.rutaexpress.envios.testutil.UsuariosPrueba;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class TicketPickingRutasTest {

    private static final String SECRETO = "test-secreto-interno-envios-seguro-32caracteres";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private CatalogoClient catalogoClient;

    @MockBean
    private PublicadorRabbitMQ publicadorRabbitMQ;

    @MockBean
    private PublicadorKafkaEnvios publicadorKafkaEnvios;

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
    @DisplayName("B16 y B21: GET /api/envios/tickets-picking no choca con /{id} y responde 200")
    void rutaLiteralNoChocaConId() throws Exception {
        mockMvc.perform(get("/api/envios/tickets-picking")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isArray());
    }

    @Test
    @DisplayName("B12: CLIENTE y AUDITOR no tienen acceso a las rutas de tickets de picking (403)")
    void clienteYAuditorSinAcceso() throws Exception {
        for (String rol : new String[]{"CLIENTE", "AUDITOR"}) {
            mockMvc.perform(get("/api/envios/tickets-picking")
                            .header("X-Servicio-Interno", SECRETO)
                            .header("X-Usuario-Oid", "oid-test")
                            .header("X-Usuario-Email", "test@rutaexpress.cl")
                            .header("X-Usuario-Roles", rol))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/envios/tickets-picking/1/preparacion")
                            .header("X-Servicio-Interno", SECRETO)
                            .header("X-Usuario-Oid", "oid-test")
                            .header("X-Usuario-Email", "test@rutaexpress.cl")
                            .header("X-Usuario-Roles", rol))
                    .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/envios/tickets-picking/1/regeneracion")
                            .header("X-Servicio-Interno", SECRETO)
                            .header("X-Usuario-Oid", "oid-test")
                            .header("X-Usuario-Email", "test@rutaexpress.cl")
                            .header("X-Usuario-Roles", rol))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    @DisplayName("B15: filtros fuera de lista blanca responden 400")
    void filtrosFueraDeListaBlanca() throws Exception {
        mockMvc.perform(get("/api/envios/tickets-picking?estado=XYZ")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/envios/tickets-picking?zona=XYZ")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/envios/tickets-picking?tamano=0")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/envios/tickets-picking?tamano=101")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/envios/tickets-picking?pagina=-1")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/envios/tickets-picking?zona=ZONA-METRO&estado=GENERADO")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("B14: OPERADOR no puede preparar (403)")
    void operadorNoPrepara() throws Exception {
        mockMvc.perform(post("/api/envios/tickets-picking/1/preparacion")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("H3: preparacion y regeneracion responden 200 y 202 con la comuna de destino serializada")
    void preparacionYRegeneracionRespondenConTicket() throws Exception {
        TicketPicking t = ticketEn(EstadoTicketPicking.GENERADO);
        mockMvc.perform(post("/api/envios/tickets-picking/" + t.getId() + "/regeneracion")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-operador")
                        .header("X-Usuario-Email", "operador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "OPERADOR"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.estado").value("GENERADO"))
                .andExpect(jsonPath("$.comunaDestino").value("Santiago"));

        mockMvc.perform(post("/api/envios/tickets-picking/" + t.getId() + "/preparacion")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", "oid-despachador")
                        .header("X-Usuario-Email", "despachador@rutaexpress.cl")
                        .header("X-Usuario-Roles", "DESPACHADOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PREPARADO"))
                .andExpect(jsonPath("$.comunaDestino").value("Santiago"));
    }
}
