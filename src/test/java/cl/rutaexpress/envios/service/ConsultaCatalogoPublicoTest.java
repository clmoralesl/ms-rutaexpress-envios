package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.client.CatalogoClient;
import cl.rutaexpress.envios.config.ConfiguracionCache;
import cl.rutaexpress.envios.dto.catalogo.ServicioCatalogoResumen;
import cl.rutaexpress.envios.exception.CatalogoNoDisponibleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(classes = {ConfiguracionCache.class, ConsultaCatalogoPublico.class})
class ConsultaCatalogoPublicoTest {

    @MockBean
    private CatalogoClient catalogoClient;
    @Autowired
    private ConsultaCatalogoPublico consulta;
    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void limpiarCache() {
        cacheManager.getCacheNames().forEach(nombre -> cacheManager.getCache(nombre).clear());
    }

    @Test
    void servicioSeCacheaTrasRespuestaExitosa() {
        when(catalogoClient.obtenerServicio(1L))
                .thenReturn(Optional.of(new ServicioCatalogoResumen(1L, "Express", 1)));
        consulta.servicio(1L);
        consulta.servicio(1L);
        verify(catalogoClient, times(1)).obtenerServicio(1L);
    }

    @Test
    void falloDelCatalogoNoSeCacheaYDevuelveVacio() {
        when(catalogoClient.obtenerServicio(2L))
                .thenThrow(new CatalogoNoDisponibleException("caido"))
                .thenReturn(Optional.of(new ServicioCatalogoResumen(2L, "Normal", 3)));
        assertTrue(consulta.servicio(2L).isEmpty());
        assertEquals("Normal", consulta.servicio(2L).orElseThrow().nombre());
        verify(catalogoClient, times(2)).obtenerServicio(2L);
    }
}
