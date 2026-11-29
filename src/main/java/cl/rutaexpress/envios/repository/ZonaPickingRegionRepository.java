package cl.rutaexpress.envios.repository;

import cl.rutaexpress.envios.entity.ZonaPickingRegion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ZonaPickingRegionRepository extends JpaRepository<ZonaPickingRegion, Integer> {
}
