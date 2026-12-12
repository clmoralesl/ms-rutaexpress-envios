package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.config.ConfiguracionCache;
import cl.rutaexpress.envios.dto.RegionConComunasResponse;
import cl.rutaexpress.envios.repository.RegionRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

// Regiones y comunas solo cambian por script SQL: se cachean 12 horas (issue #140)
@Component
public class ConsultaCatalogoGeografico {

    private final RegionRepository regionRepository;

    public ConsultaCatalogoGeografico(RegionRepository regionRepository) {
        this.regionRepository = regionRepository;
    }

    // Una lista vacia no se cachea, para no fijar un formulario sin datos
    @Cacheable(cacheNames = ConfiguracionCache.CACHE_GEOGRAFIA, unless = "#result.isEmpty()")
    @Transactional(readOnly = true)
    public List<RegionConComunasResponse> listar() {
        return regionRepository.findAllByOrderByIdRegionAsc().stream()
                .map(r -> new RegionConComunasResponse(
                        r.getIdRegion(),
                        r.getNombre(),
                        r.getComunas().stream()
                                .map(c -> new RegionConComunasResponse.ComunaItemResponse(
                                        c.getIdComuna(), c.getNombre()))
                                .toList()))
                .toList();
    }
}
