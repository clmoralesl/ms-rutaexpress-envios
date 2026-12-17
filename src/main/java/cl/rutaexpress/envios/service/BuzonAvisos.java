package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.dto.AvisoEnvioResponse;
import cl.rutaexpress.envios.dto.ConsultaAvisosResponse;
import cl.rutaexpress.envios.exception.AvisosSaturadosException;
import cl.rutaexpress.envios.security.PropietarioEnvio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Avisos recientes en memoria y consultas que esperan uno (issue #152). El cursor es
 * "arranque-secuencia": si el servicio se reinicia, un cursor antiguo recibe todo lo que hay en el buzon.
 */
@Component
public class BuzonAvisos {

    private static final Pattern FORMATO_CURSOR = Pattern.compile("^[0-9a-f]{8}-\\d{1,18}$");

    private record Registro(long secuencia, PropietarioEnvio propietario, AvisoEnvioResponse aviso) {
    }

    private record Espera(Predicate<PropietarioEnvio> esPropio, DeferredResult<ConsultaAvisosResponse> resultado) {
    }

    private final Object candado = new Object();
    private final String arranque = UUID.randomUUID().toString().substring(0, 8);
    private final Deque<Registro> registros = new ArrayDeque<>();
    private final Set<Espera> esperas = new LinkedHashSet<>();
    private final long esperaMs;
    private final int capacidad;
    private final int maximoEsperas;
    private long secuencia;

    public BuzonAvisos(@Value("${rutaexpress.avisos.espera-ms:10000}") long esperaMs,
                       @Value("${rutaexpress.avisos.capacidad:500}") int capacidad,
                       @Value("${rutaexpress.avisos.maximo-esperas:100}") int maximoEsperas) {
        this.esperaMs = esperaMs;
        this.capacidad = capacidad;
        this.maximoEsperas = maximoEsperas;
    }

    public void publicar(AvisoEnvioResponse aviso, PropietarioEnvio propietario) {
        List<Espera> porResponder = new ArrayList<>();
        ConsultaAvisosResponse respuesta;
        synchronized (candado) {
            if (registros.stream().anyMatch(r -> r.aviso().eventoId().equals(aviso.eventoId()))) {
                return; // Kafka puede entregar el mismo evento mas de una vez
            }
            registros.addLast(new Registro(++secuencia, propietario, aviso));
            if (registros.size() > capacidad) {
                registros.removeFirst();
            }
            respuesta = new ConsultaAvisosResponse(cursorActual(), List.of(aviso));
            for (Iterator<Espera> it = esperas.iterator(); it.hasNext(); ) {
                Espera espera = it.next();
                if (espera.esPropio().test(propietario)) {
                    it.remove();
                    porResponder.add(espera);
                }
            }
        }
        // Fuera del candado: setResult despacha la respuesta HTTP
        porResponder.forEach(e -> e.resultado().setResult(respuesta));
    }

    public DeferredResult<ConsultaAvisosResponse> consultar(String cursor, Predicate<PropietarioEnvio> esPropio) {
        DeferredResult<ConsultaAvisosResponse> resultado = new DeferredResult<>(esperaMs);
        // Revisar y registrar la espera en el mismo bloque: un evento no puede caer entre ambos pasos
        synchronized (candado) {
            if (cursor == null) {
                resultado.setResult(new ConsultaAvisosResponse(cursorActual(), List.of()));
                return resultado;
            }
            long desde = leerSecuencia(cursor);
            List<AvisoEnvioResponse> nuevos = registros.stream()
                    .filter(r -> r.secuencia() > desde && esPropio.test(r.propietario()))
                    .map(Registro::aviso)
                    .toList();
            if (!nuevos.isEmpty()) {
                resultado.setResult(new ConsultaAvisosResponse(cursorActual(), nuevos));
                return resultado;
            }
            if (esperas.size() >= maximoEsperas) {
                throw new AvisosSaturadosException();
            }
            // Al vencer se devuelve el cursor de este momento, no el actual: si un aviso llega justo al
            // vencer, la consulta siguiente lo recibe en lugar de saltarlo.
            ConsultaAvisosResponse sinNovedades = new ConsultaAvisosResponse(cursorActual(), List.of());
            Espera espera = new Espera(esPropio, resultado);
            esperas.add(espera);
            resultado.onTimeout(() -> resultado.setResult(sinNovedades));
            resultado.onCompletion(() -> {
                synchronized (candado) {
                    esperas.remove(espera);
                }
            });
        }
        return resultado;
    }

    int cantidadEnEspera() {
        synchronized (candado) {
            return esperas.size();
        }
    }

    private String cursorActual() {
        return arranque + "-" + secuencia;
    }

    private long leerSecuencia(String cursor) {
        if (!FORMATO_CURSOR.matcher(cursor).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cursor no valido");
        }
        return cursor.startsWith(arranque + "-") ? Long.parseLong(cursor.substring(9)) : 0L;
    }
}
