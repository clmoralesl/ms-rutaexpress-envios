package cl.rutaexpress.envios.consumer;

import cl.rutaexpress.envios.dto.AvisoEnvioResponse;
import cl.rutaexpress.envios.dto.EntradaTimeline;
import cl.rutaexpress.envios.repository.EnvioRepository;
import cl.rutaexpress.envios.service.BuzonAvisos;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Convierte los cambios ya auditados en avisos para el cliente propietario (issue #152). */
@Component
public class ConsumidorTimelineAvisos {

    private static final Logger log = LoggerFactory.getLogger(ConsumidorTimelineAvisos.class);

    private final ObjectMapper objectMapper;
    private final EnvioRepository envioRepository;
    private final BuzonAvisos buzonAvisos;

    public ConsumidorTimelineAvisos(ObjectMapper objectMapper, EnvioRepository envioRepository, BuzonAvisos buzonAvisos) {
        this.objectMapper = objectMapper;
        this.envioRepository = envioRepository;
        this.buzonAvisos = buzonAvisos;
    }

    @KafkaListener(topics = "${kafka.topic.audit-timeline:audit.timeline}",
            groupId = "${rutaexpress.avisos.grupo:envios-avisos-group}")
    public void consumir(ConsumerRecord<String, String> registro) {
        EntradaTimeline entrada = leer(registro);
        if (entrada == null || !entrada.representaCambioDeEstado()) {
            return;
        }
        envioRepository.findPropietarioById(entrada.envioId()).ifPresentOrElse(
                propietario -> buzonAvisos.publicar(new AvisoEnvioResponse(entrada.eventoId(), entrada.envioId(),
                        entrada.codigoSeguimiento(), entrada.estadoNuevo()), propietario),
                () -> log.warn("Aviso omitido: el envio no existe [envioId={}, eventoId={}]",
                        entrada.envioId(), entrada.eventoId()));
    }

    private EntradaTimeline leer(ConsumerRecord<String, String> registro) {
        if (registro.value() == null) {
            return null;
        }
        try {
            return objectMapper.readValue(registro.value(), EntradaTimeline.class);
        } catch (JsonProcessingException ex) {
            log.warn("Entrada ilegible en {} [particion={}, offset={}]; se omite",
                    registro.topic(), registro.partition(), registro.offset());
            return null;
        }
    }
}
