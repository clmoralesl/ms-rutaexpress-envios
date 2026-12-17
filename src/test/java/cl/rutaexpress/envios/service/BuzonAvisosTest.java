package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.dto.AvisoEnvioResponse;
import cl.rutaexpress.envios.dto.ConsultaAvisosResponse;
import cl.rutaexpress.envios.exception.AvisosSaturadosException;
import cl.rutaexpress.envios.security.PropietarioEnvio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class BuzonAvisosTest {

    private static final PropietarioEnvio ANA = new PropietarioEnvio("oid-ana", "ana@empresa.cl");
    private static final PropietarioEnvio LUIS = new PropietarioEnvio("oid-luis", "luis@empresa.cl");
    private static final Predicate<PropietarioEnvio> ES_ANA = ANA::equals;

    private final BuzonAvisos buzon = new BuzonAvisos(10_000, 3, 2);

    private static AvisoEnvioResponse aviso(String eventoId) {
        return new AvisoEnvioResponse(eventoId, 1L, "RTX-2026-000001", "EN_RUTA");
    }

    private static ConsultaAvisosResponse valor(DeferredResult<ConsultaAvisosResponse> r) {
        assertTrue(r.hasResult(), "la consulta debia responder de inmediato");
        return (ConsultaAvisosResponse) r.getResult();
    }

    private static List<String> eventos(ConsultaAvisosResponse r) {
        return r.avisos().stream().map(AvisoEnvioResponse::eventoId).toList();
    }

    private String cursorInicial() {
        return valor(buzon.consultar(null, ES_ANA)).cursor();
    }

    @Test
    void sinCursorEntregaLaPosicionActualSinHistorial() {
        buzon.publicar(aviso("e1"), ANA);
        ConsultaAvisosResponse r = valor(buzon.consultar(null, ES_ANA));
        assertTrue(r.avisos().isEmpty());
        assertFalse(buzon.consultar(r.cursor(), ES_ANA).hasResult());
    }

    @Test
    void despiertaSoloAlPropietario() {
        String cursor = cursorInicial();
        DeferredResult<ConsultaAvisosResponse> ana = buzon.consultar(cursor, ES_ANA);
        DeferredResult<ConsultaAvisosResponse> luis = buzon.consultar(cursor, LUIS::equals);
        buzon.publicar(aviso("e1"), LUIS);
        assertFalse(ana.hasResult());
        assertEquals(List.of("e1"), eventos(valor(luis)));
        assertEquals(1, buzon.cantidadEnEspera());
    }

    @Test
    void avisoAjenoEnElBuzonNoSeEntrega() {
        String cursor = cursorInicial();
        buzon.publicar(aviso("e1"), LUIS);
        assertFalse(buzon.consultar(cursor, ES_ANA).hasResult());
    }

    @Test
    void entregaLoOcurridoEntreDosConsultasUnaSolaVez() {
        String cursor = cursorInicial();
        buzon.publicar(aviso("e1"), ANA);
        buzon.publicar(aviso("e2"), ANA);
        ConsultaAvisosResponse r = valor(buzon.consultar(cursor, ES_ANA));
        assertEquals(List.of("e1", "e2"), eventos(r));
        assertFalse(buzon.consultar(r.cursor(), ES_ANA).hasResult());
    }

    @Test
    void eventoRepetidoPorKafkaSeIgnora() {
        String cursor = cursorInicial();
        buzon.publicar(aviso("e1"), ANA);
        buzon.publicar(aviso("e1"), ANA);
        assertEquals(List.of("e1"), eventos(valor(buzon.consultar(cursor, ES_ANA))));
    }

    @Test
    void cursorDeOtroArranqueRecibeLoQueHayEnElBuzon() {
        BuzonAvisos anterior = new BuzonAvisos(10_000, 3, 2);
        anterior.publicar(aviso("viejo1"), ANA);
        anterior.publicar(aviso("viejo2"), ANA);
        String cursorAntiguo = valor(anterior.consultar(null, ES_ANA)).cursor();
        buzon.publicar(aviso("e1"), ANA);
        assertEquals(List.of("e1"), eventos(valor(buzon.consultar(cursorAntiguo, ES_ANA))));
    }

    @Test
    void conservaSoloLosUltimosAvisos() {
        String cursor = cursorInicial();
        for (int i = 1; i <= 5; i++) buzon.publicar(aviso("e" + i), ANA);
        assertEquals(List.of("e3", "e4", "e5"), eventos(valor(buzon.consultar(cursor, ES_ANA))));
    }

    @Test
    void limitaLasConsultasEnEspera() {
        String cursor = cursorInicial();
        buzon.consultar(cursor, ES_ANA);
        buzon.consultar(cursor, ES_ANA);
        assertThrows(AvisosSaturadosException.class, () -> buzon.consultar(cursor, ES_ANA));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "0000000g-1", "00000000-", "00000000--1", "00000000-9999999999999999999"})
    void rechazaCursorMalFormado(String cursor) {
        assertThrows(ResponseStatusException.class, () -> buzon.consultar(cursor, ES_ANA));
    }
}
