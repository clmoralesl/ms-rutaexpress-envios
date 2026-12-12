package cl.rutaexpress.envios.controller;

import cl.rutaexpress.envios.TestEnvioFactory;
import cl.rutaexpress.envios.dto.AceptarEnvioRequest;
import cl.rutaexpress.envios.dto.ActualizarEstadoRequest;
import cl.rutaexpress.envios.dto.EnvioResponse;
import cl.rutaexpress.envios.dto.EventoSeguimientoDto;
import cl.rutaexpress.envios.dto.SeguimientoPublicoResponse;
import cl.rutaexpress.envios.entity.EstadoEnvio;
import cl.rutaexpress.envios.exception.CapacidadFlotaAgotadaException;
import cl.rutaexpress.envios.exception.EnvioNoEncontradoException;
import cl.rutaexpress.envios.exception.GlobalExceptionHandler;
import cl.rutaexpress.envios.exception.TransicionEstadoInvalidaException;
import cl.rutaexpress.envios.service.ConsultaCatalogoGeografico;
import cl.rutaexpress.envios.service.EnvioService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EnvioController.class)
@Import(GlobalExceptionHandler.class)
@TestPropertySource(properties = {
        "rutaexpress.secreto.interno=test-secreto-interno-envios-seguro-32caracteres"
})
class EnvioControllerTest {

    private static final String SECRETO = "test-secreto-interno-envios-seguro-32caracteres";
    private static final String OID_ADMIN = "oid-admin-123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private EnvioService envioService;

    @MockBean
    private ConsultaCatalogoGeografico consultaCatalogoGeografico;

    @Test
    @DisplayName("PUT /api/envios/{id}/estado retorna 200 OK en transicion valida")
    void testActualizarEstadoExito() throws Exception {
        ActualizarEstadoRequest request = new ActualizarEstadoRequest(EstadoEnvio.EN_BODEGA);
        EnvioResponse response = new EnvioResponse(
                1L,
                "RE-TEST-100",
                "11111111-1",
                "22222222-2",
                "Origen",
                "Destino",
                new BigDecimal("3.00"),
                EstadoEnvio.EN_BODEGA,
                LocalDateTime.now(),
                LocalDateTime.now()
        );

        when(envioService.actualizarEstado(eq(1L), eq(EstadoEnvio.EN_BODEGA), any()))
                .thenReturn(response);

        mockMvc.perform(put("/api/envios/1/estado")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.estado").value("EN_BODEGA"))
                .andExpect(jsonPath("$.codigoSeguimiento").value("RE-TEST-100"));
    }

    @Test
    @DisplayName("POST /api/envios/{id}/aceptacion retorna 409 Conflict cuando la capacidad de flota esta agotada")
    void testAceptarCapacidadAgotada() throws Exception {
        AceptarEnvioRequest request = new AceptarEnvioRequest(new BigDecimal("2.00"), null, null, null, null);

        when(envioService.aceptar(eq(2L), any(AceptarEnvioRequest.class), any()))
                .thenThrow(new CapacidadFlotaAgotadaException(2L));

        mockMvc.perform(post("/api/envios/2/aceptacion")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Capacidad de flota agotada para el servicio ID 2"));
    }

    @Test
    @DisplayName("POST /api/envios/{id}/aceptacion sin pesoVerificadoKg retorna 400 y no invoca al servicio")
    void testAceptarSinPesoVerificadoResponde400() throws Exception {
        mockMvc.perform(post("/api/envios/2/aceptacion")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"largoCm\":10,\"anchoCm\":10,\"altoCm\":10}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(envioService);
    }

    @Test
    @DisplayName("POST /api/envios/{id}/aceptacion con medidas incompletas retorna 400")
    void testAceptarMedidasIncompletasResponde400() throws Exception {
        mockMvc.perform(post("/api/envios/2/aceptacion")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pesoVerificadoKg\":2.5,\"largoCm\":10}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(envioService);
    }

    @Test
    @DisplayName("PUT /api/envios/{id}/estado retorna 400 Bad Request en transicion invalida")
    void testActualizarEstadoTransicionInvalida() throws Exception {
        ActualizarEstadoRequest request = new ActualizarEstadoRequest(EstadoEnvio.ENTREGADO);

        when(envioService.actualizarEstado(eq(3L), eq(EstadoEnvio.ENTREGADO), any()))
                .thenThrow(new TransicionEstadoInvalidaException(EstadoEnvio.CREADO, EstadoEnvio.ENTREGADO));

        mockMvc.perform(put("/api/envios/3/estado")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").exists());
    }

    @Test
    @DisplayName("PUT /api/envios/{id}/estado retorna 404 Not Found si el envio no existe")
    void testActualizarEstadoNoEncontrado() throws Exception {
        ActualizarEstadoRequest request = new ActualizarEstadoRequest(EstadoEnvio.CANCELADO);

        when(envioService.actualizarEstado(eq(999L), eq(EstadoEnvio.CANCELADO), any()))
                .thenThrow(new EnvioNoEncontradoException(999L));

        mockMvc.perform(put("/api/envios/999/estado")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No existe un envío con ID 999"));
    }

    @Test
    @DisplayName("POST /api/envios/{id}/etiqueta retorna 202 Accepted y solicita emision a q.cmd.label")
    void testSolicitarEtiquetaExito() throws Exception {
        mockMvc.perform(post("/api/envios/1/etiqueta")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "ADMIN"))
                .andExpect(status().isAccepted());

        verify(envioService).solicitarGeneracionEtiqueta(eq(1L), any());
    }

    @Test
    @DisplayName("GET /api/envios/publico/seguimiento/{codigo} retorna 200 OK con payload sanitizado")
    void testSeguimientoPublicoExito() throws Exception {
        LocalDateTime ahora = LocalDateTime.now();
        SeguimientoPublicoResponse response = new SeguimientoPublicoResponse(
                "RTX-2026-0001",
                EstadoEnvio.EN_RUTA,
                "Santiago",
                "Valparaíso",
                ahora.plusHours(24),
                "Envío Express 24h",
                "Flota de Distribución RutaExpress",
                new BigDecimal("2.50"),
                ahora,
                ahora,
                List.of(
                        new EventoSeguimientoDto(EstadoEnvio.CREADO, "Envío registrado en plataforma", ahora),
                        new EventoSeguimientoDto(EstadoEnvio.EN_RUTA, "En transporte hacia la dirección de destino", ahora)
                ),
                null
        );

        when(envioService.obtenerSeguimientoPublico(eq("RTX-2026-0001")))
                .thenReturn(response);

        mockMvc.perform(get("/api/envios/publico/seguimiento/RTX-2026-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.codigoSeguimiento").value("RTX-2026-0001"))
                .andExpect(jsonPath("$.estadoActual").value("EN_RUTA"))
                .andExpect(jsonPath("$.ciudadOrigen").value("Santiago"))
                .andExpect(jsonPath("$.ciudadDestino").value("Valparaíso"))
                .andExpect(jsonPath("$.servicioContratado").value("Envío Express 24h"))
                .andExpect(jsonPath("$.courierAsignado").value("Flota de Distribución RutaExpress"))
                .andExpect(jsonPath("$.historial").isArray());
    }

    @Test
    @DisplayName("GET /api/envios/publico/seguimiento/{codigo} retorna 404 si el codigo no existe")
    void testSeguimientoPublicoNoEncontrado() throws Exception {
        when(envioService.obtenerSeguimientoPublico(eq("INEXISTENTE")))
                .thenThrow(new EnvioNoEncontradoException("INEXISTENTE"));

        mockMvc.perform(get("/api/envios/publico/seguimiento/INEXISTENTE"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No existe un envío con código de seguimiento INEXISTENTE"));
    }
    @Test
    @DisplayName("POST /api/envios con RUT invalido retorna 400 con errores.rutRemitente y no invoca al servicio")
    void crearConRutInvalidoResponde400() throws Exception {
        var request = TestEnvioFactory.crearRequestValido("12345678-9", "11111111-1", new BigDecimal("2.00"));
        mockMvc.perform(post("/api/envios")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "CLIENTE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Error de validación en la solicitud"))
                .andExpect(jsonPath("$.errores.rutRemitente").value("El RUT del remitente no es válido"))
                .andExpect(jsonPath("$.errores.rutDestinatario").doesNotExist());
        verifyNoInteractions(envioService);
    }

    @Test
    @DisplayName("POST /api/envios acepta RUT con puntos y k minuscula")
    void crearConRutConPuntosYkResponde201() throws Exception {
        var request = TestEnvioFactory.crearRequestValido("12.345.678-5", "11223344-k", new BigDecimal("2.00"));
        when(envioService.crear(any(), any())).thenReturn(null);
        mockMvc.perform(post("/api/envios")
                        .header("X-Servicio-Interno", SECRETO)
                        .header("X-Usuario-Oid", OID_ADMIN)
                        .header("X-Usuario-Roles", "CLIENTE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated());
        verify(envioService).crear(any(), any());
    }
}
