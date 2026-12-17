package cl.rutaexpress.envios.dto;

import java.util.List;

public record ConsultaAvisosResponse(String cursor, List<AvisoEnvioResponse> avisos) {
}
