package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.dto.EventoSeguimientoDto;
import cl.rutaexpress.envios.entity.EstadoEnvio;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Reglas del rastreo publico (issue #76): el historial usa solo marcas de tiempo registradas
 * y la fecha estimada se deriva del plazo maximo del servicio, contado en dias corridos desde
 * la aceptacion. No usa el reloj del sistema.
 */
public final class ReglasSeguimientoPublico {

    private static final List<EstadoEnvio> FLUJO = List.of(
            EstadoEnvio.CREADO, EstadoEnvio.ACEPTADO, EstadoEnvio.EN_BODEGA,
            EstadoEnvio.EN_RUTA, EstadoEnvio.ENTREGADO);

    private static final Map<EstadoEnvio, String> DESCRIPCIONES = new EnumMap<>(Map.of(
            EstadoEnvio.CREADO, "Envío registrado",
            EstadoEnvio.ACEPTADO, "Envío aceptado en sucursal",
            EstadoEnvio.EN_BODEGA, "Envío en bodega",
            EstadoEnvio.EN_RUTA, "Envío en ruta hacia el destino",
            EstadoEnvio.ENTREGADO, "Envío entregado",
            EstadoEnvio.CANCELADO, "Envío cancelado"));

    private ReglasSeguimientoPublico() {
    }

    public static List<EventoSeguimientoDto> construirHistorial(
            EstadoEnvio estadoActual,
            LocalDateTime fechaCreacion,
            LocalDateTime fechaAceptacion,
            LocalDateTime fechaActualizacion) {

        List<EventoSeguimientoDto> eventos = new ArrayList<>();
        eventos.add(evento(EstadoEnvio.CREADO, fechaCreacion));

        if (estadoActual == EstadoEnvio.CANCELADO) {
            if (fechaAceptacion != null) {
                eventos.add(evento(EstadoEnvio.ACEPTADO, fechaAceptacion));
            }
            eventos.add(evento(EstadoEnvio.CANCELADO, fechaActualizacion));
            return eventos;
        }

        int indiceActual = FLUJO.indexOf(estadoActual);
        for (int i = 1; i <= indiceActual; i++) {
            EstadoEnvio etapa = FLUJO.get(i);
            LocalDateTime fecha;
            if (etapa == EstadoEnvio.ACEPTADO && fechaAceptacion != null) {
                fecha = fechaAceptacion;
            } else if (etapa == estadoActual) {
                fecha = fechaActualizacion;
            } else {
                fecha = null; // etapa alcanzada sin marca de tiempo registrada
            }
            eventos.add(evento(etapa, fecha));
        }
        return eventos;
    }

    public static LocalDateTime calcularFechaEstimada(
            EstadoEnvio estadoActual,
            LocalDateTime fechaAceptacion,
            Integer plazoMaxDias) {
        boolean enCurso = estadoActual == EstadoEnvio.ACEPTADO
                || estadoActual == EstadoEnvio.EN_BODEGA
                || estadoActual == EstadoEnvio.EN_RUTA;
        if (!enCurso || fechaAceptacion == null || plazoMaxDias == null || plazoMaxDias < 0) {
            return null;
        }
        return fechaAceptacion.plusDays(plazoMaxDias);
    }

    private static EventoSeguimientoDto evento(EstadoEnvio estado, LocalDateTime fecha) {
        return new EventoSeguimientoDto(estado, DESCRIPCIONES.get(estado), fecha);
    }
}
