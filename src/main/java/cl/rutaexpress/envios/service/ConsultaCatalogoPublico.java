package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.config.ConfiguracionCache;
import cl.rutaexpress.envios.dto.catalogo.ServicioCatalogoResumen;
import cl.rutaexpress.envios.dto.catalogo.SucursalCatalogoResumen;
import cl.rutaexpress.envios.exception.CatalogoNoDisponibleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.util.Optional;

@Component
public class ConsultaCatalogoPublico {

    private static final Logger log = LoggerFactory.getLogger(ConsultaCatalogoPublico.class);
    private final CatalogoClient catalogoClient;

    public ConsultaCatalogoPublico(CatalogoClient catalogoClient) {
        this.catalogoClient = catalogoClient;
    }

    // Con Optional, #result es el contenido: un vacio (fallo o 404) no se cachea
    @Cacheable(cacheNames = ConfiguracionCache.CACHE_SERVICIOS, unless = "#result == null")
    public Optional<ServicioCatalogoResumen> servicio(Long servicioId) {
        try {
            return catalogoClient.obtenerServicio(servicioId);
        } catch (CatalogoNoDisponibleException | RestClientException e) {
            log.warn("Rastreo publico sin datos del servicio {}: {}", servicioId, e.getMessage());
            return Optional.empty();
        }
    }

    @Cacheable(cacheNames = ConfiguracionCache.CACHE_SUCURSALES, unless = "#result == null")
    public Optional<SucursalCatalogoResumen> sucursal(Long sucursalId) {
        try {
            return catalogoClient.obtenerSucursal(sucursalId);
        } catch (CatalogoNoDisponibleException | RestClientException e) {
            log.warn("Rastreo publico sin datos de la sucursal {}: {}", sucursalId, e.getMessage());
            return Optional.empty();
        }
    }
}
