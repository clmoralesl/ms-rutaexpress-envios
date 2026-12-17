package cl.rutaexpress.envios.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Campos de audit.timeline que usa envios. Los demas se ignoran para admitir cambios aditivos del productor. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record EntradaTimeline(Long envioId, String codigoSeguimiento, String eventoId,
                              String estadoAnterior, String estadoNuevo) {

    /** La creacion (sin estado anterior) y los hechos que no cambian el estado no se avisan. */
    public boolean representaCambioDeEstado() {
        return envioId != null && codigoSeguimiento != null && eventoId != null
                && estadoAnterior != null && estadoNuevo != null && !estadoAnterior.equals(estadoNuevo);
    }
}
