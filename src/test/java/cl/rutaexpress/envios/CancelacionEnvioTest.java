package cl.rutaexpress.envios;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.dto.EventoEnvioKafka;
import cl.rutaexpress.envios.entity.Envio;
import cl.rutaexpress.envios.entity.EstadoEnvio;
import cl.rutaexpress.envios.entity.MotivoCancelacion;
import cl.rutaexpress.envios.service.NormalizadorTextoLibre;
import cl.rutaexpress.envios.exception.CatalogoNoDisponibleException;
import cl.rutaexpress.envios.publisher.PublicadorKafkaEnvios;
import cl.rutaexpress.envios.publisher.PublicadorRabbitMQ;
import cl.rutaexpress.envios.repository.ComunaRepository;
import cl.rutaexpress.envios.repository.EnvioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class CancelacionEnvioTest {

    private static final String SECRETO = "test-secreto-interno-envios-seguro-32caracteres";
    private static final String OID_DESPACHADOR = "00000000-0000-0000-0000-despachador1";
    private static final String OID_CLIENTE = "11111111-aaaa-bbbb-cccc-000000000001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EnvioRepository envioRepository;

    @Autowired
    private ComunaRepository comunaRepository;

    @MockBean
    private CatalogoClient catalogoClient;

    @MockBean
    private PublicadorRabbitMQ publicadorRabbitMQ;

    @MockBean
    private PublicadorKafkaEnvios publicadorKafkaEnvios;

    @BeforeEach
    void setUp() {
        envioRepository.deleteAll();
    }

    private MockHttpServletRequestBuilder comoDespachador(MockHttpServletRequestBuilder builder) {
        return builder.header("X-Servicio-Interno", SECRETO)
                .header("X-Usuario-Oid", OID_DESPACHADOR)
                .header("X-Usuario-Email", "despachador@rutaexpress.cl")
                .header("X-Usuario-Roles", "DESPACHADOR");
    }

    private Long persistirConServicio(EstadoEnvio estado, Long servicioId) {
        Long id = TestEnvioFactory.persistirPreregistrado(envioRepository, comunaRepository, servicioId);
        Envio e = envioRepository.findById(id).orElseThrow();
        e.setEstado(estado);
        return envioRepository.save(e).getId();
    }

    private ResultActions cancelar(Long id, String cuerpo) throws Exception {
        return mockMvc.perform(comoDespachador(post("/api/envios/" + id + "/cancelacion"))
                .contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }

    private Map<String, Object> detallesKafka() {
        ArgumentCaptor<EventoEnvioKafka> c = ArgumentCaptor.forClass(EventoEnvioKafka.class);
        verify(publicadorKafkaEnvios).publicarEvento(c.capture());
        assertEquals(EstadoEnvio.CANCELADO, c.getValue().estadoNuevo());
        return c.getValue().detalles();
    }

    @Test
    void sinMotivoResponde400() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        cancelar(id, "{\"detalle\":\"x\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.motivo").exists());
        assertEquals(EstadoEnvio.ACEPTADO, envioRepository.findById(id).orElseThrow().getEstado());
        verifyNoInteractions(catalogoClient, publicadorKafkaEnvios);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DESCONOCIDO", "otro", "cliente_desiste"})
    void motivoDesconocidoResponde400(String motivo) throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        cancelar(id, "{\"motivo\":\"" + motivo + "\"}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.motivoValido").exists());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"motivo\":\"OTRO\"}", "{\"motivo\":\"OTRO\",\"detalle\":\"   \\n \"}"})
    void otroSinDetalleResponde400(String cuerpo) throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        cancelar(id, cuerpo).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.detallePresenteSiOtro").exists());
    }

    @Test
    void detalleDemasiadoLargoResponde400() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        cancelar(id, "{\"motivo\":\"OTRO\",\"detalle\":\"" + "a".repeat(301) + "\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.detalle").exists());
    }

    @Test
    void detalleConCaracteresInvisiblesResponde400() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        cancelar(id, "{\"motivo\":\"OTRO\",\"detalle\":\"texto\\u202Einvertido\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.detalleSinCaracteresInvisibles").exists());
    }

    @Test
    void detalleQueCreceAlNormalizarResponde400() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        String detalle = "\u0958".repeat(300);
        assertTrue(NormalizadorTextoLibre.normalizar(detalle).length() > 300);
        cancelar(id, "{\"motivo\":\"OTRO\",\"detalle\":\"" + detalle + "\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.detalleNormalizadoDentroDelLimite").exists());
        assertEquals(EstadoEnvio.ACEPTADO, envioRepository.findById(id).orElseThrow().getEstado());
    }

    @Test
    void desdeAceptadoGuardaYDevuelveCupo() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        cancelar(id, "{\"motivo\":\"OTRO\",\"detalle\":\"  el cliente\\nllamo   dos veces \"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado", is("CANCELADO")));
        Envio e = envioRepository.findById(id).orElseThrow();
        assertEquals(MotivoCancelacion.OTRO, e.getMotivoCancelacion());
        assertEquals("el cliente llamo dos veces", e.getDetalleCancelacion());
        assertEquals("despachador@rutaexpress.cl", e.getCanceladoPorEmail());
        assertNotNull(e.getFechaCancelacion());
        verify(catalogoClient, times(1)).devolverCapacidad(2L);
        Map<String, Object> d = detallesKafka();
        assertEquals("OTRO", d.get("motivo"));
        assertEquals("el cliente llamo dos veces", d.get("detalle"));
        assertEquals(Boolean.TRUE, d.get("cupoDevuelto"));
    }

    @Test
    void desdeEnBodegaDevuelveCupo() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.EN_BODEGA, 3L);
        cancelar(id, "{\"motivo\":\"PAQUETE_NO_ADMITIDO\"}").andExpect(status().isOk());
        verify(catalogoClient, times(1)).devolverCapacidad(3L);
        assertNull(envioRepository.findById(id).orElseThrow().getDetalleCancelacion());
        assertEquals(Boolean.TRUE, detallesKafka().get("cupoDevuelto"));
    }

    @Test
    void desdeCreadoNoLlamaAlCatalogo() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.CREADO, 2L);
        cancelar(id, "{\"motivo\":\"CLIENTE_DESISTE\"}").andExpect(status().isOk());
        verify(catalogoClient, never()).devolverCapacidad(any());
        Map<String, Object> d = detallesKafka();
        assertTrue(d.containsKey("cupoDevuelto"));
        assertNull(d.get("cupoDevuelto"));
    }

    @ParameterizedTest
    @EnumSource(value = EstadoEnvio.class, names = {"EN_RUTA", "ENTREGADO", "CANCELADO"})
    void estadoNoCancelableResponde409(EstadoEnvio estado) throws Exception {
        Long id = persistirConServicio(estado, 2L);
        cancelar(id, "{\"motivo\":\"CLIENTE_DESISTE\"}").andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo", is("ENVIO_NO_CANCELABLE")));
        assertNull(envioRepository.findById(id).orElseThrow().getMotivoCancelacion());
        verifyNoInteractions(catalogoClient, publicadorKafkaEnvios);
    }

    @ParameterizedTest
    @ValueSource(classes = {CatalogoNoDisponibleException.class, IllegalStateException.class})
    void catalogoCaidoNoRevierte(Class<? extends RuntimeException> tipo) throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        doThrow(tipo.getConstructor(String.class).newInstance("caido")).when(catalogoClient).devolverCapacidad(2L);
        cancelar(id, "{\"motivo\":\"DATOS_INCORRECTOS\"}").andExpect(status().isOk());
        assertEquals(EstadoEnvio.CANCELADO, envioRepository.findById(id).orElseThrow().getEstado());
        assertEquals(Boolean.FALSE, detallesKafka().get("cupoDevuelto"));
    }

    @Test
    void putConCanceladoResponde400() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        mockMvc.perform(comoDespachador(put("/api/envios/" + id + "/estado"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"CANCELADO\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje", containsString("/cancelacion")));
        assertEquals(EstadoEnvio.ACEPTADO, envioRepository.findById(id).orElseThrow().getEstado());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "OPERADOR", "AUDITOR"})
    void rolesSinPermisoReciben403(String rol) throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        mockMvc.perform(post("/api/envios/" + id + "/cancelacion")
                        .header("X-Servicio-Interno", SECRETO).header("X-Usuario-Oid", OID_CLIENTE)
                        .header("X-Usuario-Roles", rol)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"CLIENTE_DESISTE\"}"))
                .andExpect(status().isForbidden());
        assertEquals(EstadoEnvio.ACEPTADO, envioRepository.findById(id).orElseThrow().getEstado());
        verifyNoInteractions(catalogoClient);
    }

    @Test
    void rastreoPublicoNoExponeMotivo() throws Exception {
        Long id = persistirConServicio(EstadoEnvio.ACEPTADO, 2L);
        cancelar(id, "{\"motivo\":\"OTRO\",\"detalle\":\"dato interno reservado\"}").andExpect(status().isOk());
        String codigo = envioRepository.findById(id).orElseThrow().getCodigoSeguimiento();
        String json = mockMvc.perform(get("/api/envios/publico/seguimiento/" + codigo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoActual", is("CANCELADO")))
                .andReturn().getResponse().getContentAsString();
        for (String prohibido : List.of("motivo", "OTRO", "dato interno reservado", "despachador@", "canceladoPor")) {
            assertFalse(json.contains(prohibido), "el rastreo publico expone: " + prohibido);
        }
    }
}
