package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.config.ConfiguracionCache;
import cl.rutaexpress.envios.dto.RegionConComunasResponse;
import cl.rutaexpress.envios.entity.Region;
import cl.rutaexpress.envios.repository.RegionRepository;
import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(classes = {ConfiguracionCache.class, ConsultaCatalogoGeografico.class})
class ConsultaCatalogoGeograficoCacheTest {

    @MockBean
    private RegionRepository regionRepository;
    @Autowired
    private ConsultaCatalogoGeografico consulta;
    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void limpiarCache() {
        cacheManager.getCacheNames().forEach(nombre -> cacheManager.getCache(nombre).clear());
    }

    @Test
    void segundaLlamadaUsaLaCache() {
        when(regionRepository.findAllByOrderByIdRegionAsc())
                .thenReturn(List.of(new Region(13, "Metropolitana")));
        List<RegionConComunasResponse> primera = consulta.listar();
        List<RegionConComunasResponse> segunda = consulta.listar();
        verify(regionRepository, times(1)).findAllByOrderByIdRegionAsc();
        assertEquals(primera, segunda);
    }

    @Test
    void listaVaciaNoSeCachea() {
        when(regionRepository.findAllByOrderByIdRegionAsc())
                .thenReturn(List.of())
                .thenReturn(List.of(new Region(13, "Metropolitana")));
        assertTrue(consulta.listar().isEmpty());
        assertEquals(1, consulta.listar().size());
        verify(regionRepository, times(2)).findAllByOrderByIdRegionAsc();
    }

    @Test
    void falloDelRepositorioNoSeCachea() {
        when(regionRepository.findAllByOrderByIdRegionAsc())
                .thenThrow(new DataAccessResourceFailureException("Oracle no disponible"))
                .thenReturn(List.of(new Region(13, "Metropolitana")));
        assertThrows(DataAccessResourceFailureException.class, () -> consulta.listar());
        assertEquals(1, consulta.listar().size());
        verify(regionRepository, times(2)).findAllByOrderByIdRegionAsc();
    }

    @Test
    void listaCacheadaEsInmutable() {
        when(regionRepository.findAllByOrderByIdRegionAsc())
                .thenReturn(List.of(new Region(13, "Metropolitana")));
        List<RegionConComunasResponse> lista = consulta.listar();
        assertThrows(UnsupportedOperationException.class, () -> lista.remove(0));
        assertThrows(UnsupportedOperationException.class, () -> lista.get(0).comunas().add(null));
    }

    @Test
    void cacheGeograficaEsPropia() {
        CaffeineCache geografia = (CaffeineCache) cacheManager.getCache(ConfiguracionCache.CACHE_GEOGRAFIA);
        CaffeineCache servicios = (CaffeineCache) cacheManager.getCache(ConfiguracionCache.CACHE_SERVICIOS);
        Cache<Object, Object> nativaGeo = geografia.getNativeCache();
        Duration expiracion = Duration.ofNanos(nativaGeo.policy().expireAfterWrite().orElseThrow()
                .getExpiresAfter(java.util.concurrent.TimeUnit.NANOSECONDS));
        assertEquals(Duration.ofHours(12), expiracion);
        assertEquals(1L, nativaGeo.policy().eviction().orElseThrow().getMaximum());
        assertNotSame(nativaGeo, servicios.getNativeCache());
    }
}
