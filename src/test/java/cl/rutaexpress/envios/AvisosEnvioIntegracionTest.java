package cl.rutaexpress.envios;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.entity.Comuna;
import cl.rutaexpress.envios.entity.Envio;
import cl.rutaexpress.envios.entity.EstadoEnvio;
import cl.rutaexpress.envios.entity.Region;
import cl.rutaexpress.envios.repository.ComunaRepository;
import cl.rutaexpress.envios.repository.EnvioRepository;
import cl.rutaexpress.envios.repository.RegionRepository;
import com.jayway.jsonpath.JsonPath;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.EmbeddedKafkaBroker;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.kafka.test.utils.KafkaTestUtils;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Recorrido completo: audit.timeline (broker embebido), propietario en H2 y respuesta HTTP en espera. */
@SpringBootTest(properties = {
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}",
        "spring.kafka.listener.auto-startup=true",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        // Base propia: al cerrarse este contexto, create-drop borraria las tablas de las demas pruebas
        "spring.datasource.url=jdbc:h2:mem:avisosdb;DB_CLOSE_DELAY=-1;MODE=Oracle;INIT=CREATE SCHEMA IF NOT EXISTS USER_ENVIOS"})
@AutoConfigureMockMvc
@EmbeddedKafka(partitions = 1, topics = "audit.timeline")
@DirtiesContext
class AvisosEnvioIntegracionTest {

    private static final String SECRETO = "test-secreto-interno-envios-seguro-32caracteres";

    @Autowired private MockMvc mockMvc;
    @Autowired private EmbeddedKafkaBroker broker;
    @Autowired private EnvioRepository envioRepository;
    @Autowired private ComunaRepository comunaRepository;
    @Autowired private RegionRepository regionRepository;
    @MockBean private CatalogoClient catalogoClient;

    private KafkaTemplate<String, String> productor;
    private Long envioDeAna;

    @BeforeEach
    void preparar() {
        productor = new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
                KafkaTestUtils.producerProps(broker), new StringSerializer(), new StringSerializer()));
        Region region = regionRepository.findById(13)
                .orElseGet(() -> regionRepository.save(new Region(13, "Metropolitana de Santiago")));
        Comuna comuna = comunaRepository.findById(13101)
                .orElseGet(() -> comunaRepository.save(new Comuna(13101, "Santiago", region)));
        Envio envio = new Envio("RTX-AVISO-001", "11111111-1", "22222222-2", "Calle A", "100", null, comuna,
                "Av B", "200", null, comuna, new BigDecimal("2.50"), EstadoEnvio.CREADO);
        envio.setCreadoPorOid("oid-personal");
        envio.setRemitenteEmail("ana@empresa.cl");
        envioDeAna = envioRepository.save(envio).getId();
    }

    @AfterEach
    void limpiar() {
        envioRepository.deleteById(envioDeAna);
    }

    private MockHttpServletRequestBuilder consulta(String oid, String correo, String roles, String cursor) {
        MockHttpServletRequestBuilder r = get("/api/envios/avisos").header("X-Servicio-Interno", SECRETO)
                .header("X-Usuario-Oid", oid).header("X-Usuario-Email", correo).header("X-Usuario-Roles", roles);
        return cursor == null ? r : r.param("cursor", cursor);
    }

    private String cursorInicial(String oid, String correo) throws Exception {
        MvcResult r = mockMvc.perform(consulta(oid, correo, "CLIENTE", null)).andReturn();
        return JsonPath.read(mockMvc.perform(asyncDispatch(r)).andReturn().getResponse().getContentAsString(), "$.cursor");
    }

    private void publicar(String eventoId, String anterior, String nuevo) {
        String estadoAnterior = anterior == null ? "null" : "\"" + anterior + "\"";
        productor.send("audit.timeline", String.valueOf(envioDeAna), """
                {"envioId":%d,"codigoSeguimiento":"RTX-AVISO-001","eventoId":"%s","estadoAnterior":%s,"estadoNuevo":"%s",
                 "usuarioEmail":"despacho@rutaexpress.cl","usuarioRol":"DESPACHADOR","fechaEvento":"2026-12-17T10:00:00",
                 "topicoOrigen":"shipments.events","particionOrigen":1,"offsetOrigen":7}
                """.formatted(envioDeAna, eventoId, estadoAnterior, nuevo));
    }

    @Test
    void cambioDeEstadoLlegaSoloAlPropietarioYOmiteLoQueNoEsCambio() throws Exception {
        String cursorAna = cursorInicial("oid-ana", "Ana@Empresa.cl");
        MvcResult ana = mockMvc.perform(consulta("oid-ana", "Ana@Empresa.cl", "CLIENTE", cursorAna)).andReturn();
        // ADMIN ademas de CLIENTE: ver todos los envios no significa recibir avisos ajenos
        MvcResult luis = mockMvc.perform(consulta("oid-luis", "luis@empresa.cl", "ADMIN,CLIENTE", cursorAna)).andReturn();

        productor.send("audit.timeline", "x", "{no es json");
        publicar("creacion", null, "CREADO");
        publicar("ticket", "ACEPTADO", "ACEPTADO");
        publicar("cambio", "ACEPTADO", "EN_BODEGA");

        ana.getAsyncResult(8000);
        mockMvc.perform(asyncDispatch(ana)).andExpect(status().isOk())
                .andExpect(jsonPath("$.avisos", hasSize(1)))
                .andExpect(jsonPath("$.avisos[0].eventoId").value("cambio"))
                .andExpect(jsonPath("$.avisos[0].codigoSeguimiento").value("RTX-AVISO-001"))
                .andExpect(jsonPath("$.avisos[0].estado").value("EN_BODEGA"))
                .andExpect(jsonPath("$.avisos[0].usuarioEmail").doesNotExist());
        assertThrows(IllegalStateException.class, () -> luis.getAsyncResult(500));
    }

    @Test
    void soloElRolClientePuedeConsultar() throws Exception {
        for (String rol : new String[]{"ADMIN", "DESPACHADOR", "OPERADOR", "AUDITOR", ""}) {
            mockMvc.perform(consulta("oid-x", "x@empresa.cl", rol, null)).andExpect(status().isForbidden());
        }
    }

    @Test
    void cursorMalFormadoResponde400() throws Exception {
        mockMvc.perform(consulta("oid-ana", "ana@empresa.cl", "CLIENTE", "abc")).andExpect(status().isBadRequest());
    }
}
