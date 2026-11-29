package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.dto.EventoSeguimientoDto;
import cl.rutaexpress.envios.entity.EstadoEnvio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static cl.rutaexpress.envios.entity.EstadoEnvio.*;
import static cl.rutaexpress.envios.service.ReglasSeguimientoPublico.calcularFechaEstimada;
import static cl.rutaexpress.envios.service.ReglasSeguimientoPublico.construirHistorial;
import static org.junit.jupiter.api.Assertions.*;

class ReglasSeguimientoPublicoTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 11, 20, 9, 0);   // creacion
    private static final LocalDateTime T1 = LocalDateTime.of(2026, 11, 20, 15, 30); // aceptacion (viernes)
    private static final LocalDateTime T2 = LocalDateTime.of(2026, 11, 22, 11, 15); // ultima actualizacion

    private static List<EstadoEnvio> estados(List<EventoSeguimientoDto> h) {
        return h.stream().map(EventoSeguimientoDto::estado).toList();
    }

    private static List<LocalDateTime> fechas(List<EventoSeguimientoDto> h) {
        return h.stream().map(EventoSeguimientoDto::fecha).toList();
    }

    @Test
    void creadoSinAceptacionSoloTieneEventoDeCreacion() {
        List<EventoSeguimientoDto> h = construirHistorial(CREADO, T0, null, T0);
        assertEquals(List.of(CREADO), estados(h));
        assertEquals(T0, h.get(0).fecha());
    }

    @Test
    void enRutaMuestraIntermediosSinFechaInventada() {
        List<EventoSeguimientoDto> h = construirHistorial(EN_RUTA, T0, T1, T2);
        assertEquals(List.of(CREADO, ACEPTADO, EN_BODEGA, EN_RUTA), estados(h));
        assertEquals(Arrays.asList(T0, T1, null, T2), fechas(h));
    }

    @Test
    void entregadoSoloUsaMarcasDeTiempoReales() {
        List<EventoSeguimientoDto> h = construirHistorial(ENTREGADO, T0, T1, T2);
        assertEquals(List.of(CREADO, ACEPTADO, EN_BODEGA, EN_RUTA, ENTREGADO), estados(h));
        assertEquals(Arrays.asList(T0, T1, null, null, T2), fechas(h));
    }

    @Test
    void canceladoTrasAceptacionConservaAceptacion() {
        List<EventoSeguimientoDto> h = construirHistorial(CANCELADO, T0, T1, T2);
        assertEquals(List.of(CREADO, ACEPTADO, CANCELADO), estados(h));
        assertEquals(Arrays.asList(T0, T1, T2), fechas(h));
    }

    @Test
    void canceladoSinAceptacion() {
        List<EventoSeguimientoDto> h = construirHistorial(CANCELADO, T0, null, T2);
        assertEquals(List.of(CREADO, CANCELADO), estados(h));
        assertEquals(Arrays.asList(T0, T2), fechas(h));
    }

    @Test
    void envioLegadoSinFechaAceptacionNoInventaLaAceptacion() {
        List<EventoSeguimientoDto> h = construirHistorial(EN_BODEGA, T0, null, T2);
        assertEquals(List.of(CREADO, ACEPTADO, EN_BODEGA), estados(h));
        assertEquals(Arrays.asList(T0, null, T2), fechas(h));
    }

    @Test
    void aceptadoLegadoSinFechaAceptacionUsaUltimaActualizacion() {
        List<EventoSeguimientoDto> h = construirHistorial(ACEPTADO, T0, null, T2);
        assertEquals(Arrays.asList(T0, T2), fechas(h));
    }

    @Test
    void creacionNulaNoSeReemplazaPorElReloj() {
        List<EventoSeguimientoDto> h = construirHistorial(CREADO, null, null, null);
        assertNull(h.get(0).fecha());
    }

    @ParameterizedTest
    @EnumSource(EstadoEnvio.class)
    void ningunaFechaEsPosteriorALaUltimaActualizacionNiDesordenada(EstadoEnvio estado) {
        List<EventoSeguimientoDto> h = construirHistorial(estado, T0, estado == CREADO ? null : T1, T2);
        LocalDateTime anterior = LocalDateTime.MIN;
        for (EventoSeguimientoDto e : h) {
            if (e.fecha() == null) {
                continue;
            }
            assertFalse(e.fecha().isAfter(T2), "Fecha posterior a la ultima actualizacion en " + e.estado());
            assertFalse(e.fecha().isBefore(anterior), "Historial desordenado en " + e.estado());
            anterior = e.fecha();
        }
    }

    @Test
    void fechaEstimadaEsAceptacionMasPlazoMaximo() {
        assertEquals(T1.plusDays(3), calcularFechaEstimada(EN_BODEGA, T1, 3));
    }

    @Test
    void fechaEstimadaCuentaDiasCorridos() {
        LocalDateTime estimada = calcularFechaEstimada(ACEPTADO, T1, 1);
        assertEquals(DayOfWeek.SATURDAY, estimada.getDayOfWeek());
    }

    @Test
    void fechaEstimadaSinAceptacionEsNula() {
        assertNull(calcularFechaEstimada(CREADO, null, 3));
    }

    @Test
    void fechaEstimadaSinPlazoEsNula() {
        assertNull(calcularFechaEstimada(ACEPTADO, T1, null));
    }

    @ParameterizedTest
    @EnumSource(value = EstadoEnvio.class, names = {"ENTREGADO", "CANCELADO"})
    void fechaEstimadaNoAplicaAEstadosFinales(EstadoEnvio estado) {
        assertNull(calcularFechaEstimada(estado, T1, 3));
    }
}
