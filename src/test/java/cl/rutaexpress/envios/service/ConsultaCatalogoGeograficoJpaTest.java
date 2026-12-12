package cl.rutaexpress.envios.service;

import cl.rutaexpress.envios.dto.RegionConComunasResponse;
import cl.rutaexpress.envios.repository.RegionRepository;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.QueryHint;
import org.hibernate.SessionFactory;
import org.hibernate.jpa.HibernateHints;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.QueryHints;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// H2 de pruebas con import.sql: 16 regiones y 346 comunas (issue #140)
@DataJpaTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ConsultaCatalogoGeografico.class)
class ConsultaCatalogoGeograficoJpaTest {

    @Autowired
    private ConsultaCatalogoGeografico consulta;
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void unaSolaSentenciaYContenidoCompleto() {
        Statistics estadisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estadisticas.clear();

        List<RegionConComunasResponse> regiones = consulta.listar();

        assertEquals(1, estadisticas.getPrepareStatementCount());
        assertEquals(16, regiones.size());
        assertEquals(346, regiones.stream().mapToInt(r -> r.comunas().size()).sum());
        assertEquals(1, regiones.get(0).idRegion());
    }

    @Test
    void consultaDeclaraFetchSizeSuficiente() throws NoSuchMethodException {
        QueryHints sugerencias = RegionRepository.class
                .getMethod("findAllByOrderByIdRegionAsc").getAnnotation(QueryHints.class);
        assertNotNull(sugerencias);
        QueryHint fetchSize = Arrays.stream(sugerencias.value())
                .filter(h -> HibernateHints.HINT_FETCH_SIZE.equals(h.name()))
                .findFirst().orElseThrow();
        assertTrue(Integer.parseInt(fetchSize.value()) >= 400,
                "fetchSize debe traer las 346 comunas en un solo viaje de red");
    }
}
