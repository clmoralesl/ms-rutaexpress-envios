package cl.rutaexpress.envios.dto.catalogo;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SucursalCatalogoResumen(Long id, String nombre, String calle, String numero, Integer idComuna) {
}
