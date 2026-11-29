package cl.rutaexpress.envios.repository;

import cl.rutaexpress.envios.entity.EstadoTicketPicking;
import cl.rutaexpress.envios.entity.TicketPicking;
import cl.rutaexpress.envios.entity.ZonaPicking;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TicketPickingRepository extends JpaRepository<TicketPicking, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000"))
    @Query("select t from TicketPicking t join fetch t.envio where t.id = :id")
    Optional<TicketPicking> findByIdParaActualizar(@Param("id") Long id);

    @Query(value = "select t from TicketPicking t join fetch t.envio e join fetch e.comunaDestino "
            + "where e.estado <> cl.rutaexpress.envios.entity.EstadoEnvio.CANCELADO "
            + "and (:estado is null or t.estado = :estado) and (:zona is null or t.zonaPicking = :zona)",
           countQuery = "select count(t) from TicketPicking t join t.envio e "
            + "where e.estado <> cl.rutaexpress.envios.entity.EstadoEnvio.CANCELADO "
            + "and (:estado is null or t.estado = :estado) and (:zona is null or t.zonaPicking = :zona)")
    Page<TicketPicking> buscar(@Param("estado") EstadoTicketPicking estado, @Param("zona") ZonaPicking zona, Pageable pageable);

    long countByEnvioId(Long envioId);

    @Query("select t from TicketPicking t join fetch t.envio where t.envio.id = :envioId")
    Optional<TicketPicking> findByEnvioId(@Param("envioId") Long envioId);
}
