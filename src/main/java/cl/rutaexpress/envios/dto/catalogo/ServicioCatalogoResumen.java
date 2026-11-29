package cl.rutaexpress.envios.dto.catalogo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ServicioCatalogoResumen(Long id, String nombre, Integer plazoMaxDias) {
}
