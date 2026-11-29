package cl.rutaexpress.envios.dto;

import cl.rutaexpress.envios.entity.MotivoCancelacion;
import cl.rutaexpress.envios.service.NormalizadorTextoLibre;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CancelarEnvioRequest(
        @NotBlank(message = "El motivo de cancelacion es obligatorio")
        String motivo,
        @Size(max = 300, message = "El detalle no puede superar 300 caracteres")
        String detalle
) {
    @AssertTrue(message = "El motivo de cancelacion no es valido")
    @JsonIgnore
    public boolean isMotivoValido() {
        return motivo == null || motivo.isBlank() || MotivoCancelacion.desde(motivo).isPresent();
    }

    @AssertTrue(message = "El detalle es obligatorio cuando el motivo es OTRO")
    @JsonIgnore
    public boolean isDetallePresenteSiOtro() {
        return !"OTRO".equals(motivo) || NormalizadorTextoLibre.normalizar(detalle) != null;
    }

    @AssertTrue(message = "El detalle contiene caracteres no permitidos")
    @JsonIgnore
    public boolean isDetalleSinCaracteresInvisibles() {
        return !NormalizadorTextoLibre.contieneNoPermitidos(detalle);
    }

    @AssertTrue(message = "El detalle no puede superar 300 caracteres")
    @JsonIgnore
    public boolean isDetalleNormalizadoDentroDelLimite() {
        String normalizado = NormalizadorTextoLibre.normalizar(detalle);
        return normalizado == null || normalizado.length() <= 300;
    }

    public String detalleNormalizado() {
        return NormalizadorTextoLibre.normalizar(detalle);
    }
}
