package cl.rutaexpress.envios.dto;

/** Aviso para el cliente. No incluye quien hizo el cambio: es un dato interno. */
public record AvisoEnvioResponse(String eventoId, Long envioId, String codigoSeguimiento, String estado) {
}
