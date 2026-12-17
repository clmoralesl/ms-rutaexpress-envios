package cl.rutaexpress.envios.controller;

import cl.rutaexpress.envios.dto.ConsultaAvisosResponse;
import cl.rutaexpress.envios.security.PoliticaAcceso;
import cl.rutaexpress.envios.security.UsuarioActual;
import cl.rutaexpress.envios.service.BuzonAvisos;
import cl.rutaexpress.envios.service.NormalizadorCorreo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.DeferredResult;

@RestController
@RequestMapping("/api/envios/avisos")
public class AvisoEnvioController {

    private final BuzonAvisos buzonAvisos;
    private final PoliticaAcceso politicaAcceso;

    public AvisoEnvioController(BuzonAvisos buzonAvisos, PoliticaAcceso politicaAcceso) {
        this.buzonAvisos = buzonAvisos;
        this.politicaAcceso = politicaAcceso;
    }

    @GetMapping
    public DeferredResult<ConsultaAvisosResponse> consultar(
            @RequestParam(required = false) String cursor, UsuarioActual usuario) {
        politicaAcceso.validarPuedeRecibirAvisos(usuario);
        String correo = NormalizadorCorreo.normalizarOpcional(usuario.email());
        return buzonAvisos.consultar(cursor, propietario -> politicaAcceso.esPropietario(usuario, propietario, correo));
    }
}
