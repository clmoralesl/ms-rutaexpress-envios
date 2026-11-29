package cl.rutaexpress.envios.config;

import cl.rutaexpress.envios.exception.TicketPickingNoEncontradoException;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.backoff.ExponentialBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;

import java.util.Map;

@Configuration
public class TopologiaTicketsConfig {

    public static final String COLA = "q.evt.ticket.generado";
    public static final String COLA_DLQ = "q.evt.ticket.generado.dlq";
    public static final String CLAVE = "ticket.generado";
    public static final String CLAVE_MUERTA = "ticket.generado.dead";
    public static final int INTENTOS = 4;

    @Value("${rutaexpress.mensajeria.tickets-generados.max-length:10000}")
    private int maxLength;

    @Value("${rutaexpress.mensajeria.tickets-generados.message-ttl:86400000}")
    private int messageTtl;

    @Value("${rutaexpress.mensajeria.tickets-generados.dlq-max-length:50000}")
    private int dlqMaxLength;

    @Value("${rutaexpress.mensajeria.tickets-generados.dlq-message-ttl:604800000}")
    private int dlqMessageTtl;

    @Bean
    public DirectExchange exchangeDeadLetterTickets() {
        return ExchangeBuilder.directExchange(RabbitMQConfig.EXCHANGE_DEAD_LETTER).durable(true).build();
    }

    @Bean
    public Queue colaTicketsGenerados() {
        return QueueBuilder.durable(COLA)
                .quorum()
                .deadLetterExchange(RabbitMQConfig.EXCHANGE_DEAD_LETTER)
                .deadLetterRoutingKey(CLAVE_MUERTA)
                .maxLength(maxLength)
                .ttl(messageTtl)
                .build();
    }

    @Bean
    public Queue colaTicketsGeneradosDlq() {
        return QueueBuilder.durable(COLA_DLQ)
                .quorum()
                .maxLength(dlqMaxLength)
                .ttl(dlqMessageTtl)
                .build();
    }

    @Bean
    public Binding enlaceTicketsGeneradosDirecto(DirectExchange cmdDirectExchange, Queue colaTicketsGenerados) {
        return BindingBuilder.bind(colaTicketsGenerados).to(cmdDirectExchange).with(CLAVE);
    }

    @Bean
    public Binding enlaceTicketsGeneradosDlq(DirectExchange exchangeDeadLetterTickets, Queue colaTicketsGeneradosDlq) {
        return BindingBuilder.bind(colaTicketsGeneradosDlq).to(exchangeDeadLetterTickets).with(CLAVE_MUERTA);
    }

    /** Regla de reintento: permanentes van directo a DLQ; el resto se reintenta hasta INTENTOS. */
    public static SimpleRetryPolicy politicaReintentos(int intentos) {
        Map<Class<? extends Throwable>, Boolean> reintentables = Map.of(
                TicketPickingNoEncontradoException.class, false,
                IllegalArgumentException.class, false,
                MessageConversionException.class, false,
                AmqpRejectAndDontRequeueException.class, false);
        return new SimpleRetryPolicy(intentos, reintentables, true, true);
    }

    @Bean
    public SimpleRabbitListenerContainerFactory fabricaTicketsGenerados(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory) {
        SimpleRabbitListenerContainerFactory fabrica = new SimpleRabbitListenerContainerFactory();
        configurer.configure(fabrica, connectionFactory); // respeta auto-startup=false de las pruebas
        fabrica.setAcknowledgeMode(AcknowledgeMode.AUTO);
        fabrica.setDefaultRequeueRejected(false);
        fabrica.setPrefetchCount(5);
        ExponentialBackOffPolicy espera = new ExponentialBackOffPolicy();
        espera.setInitialInterval(1000);
        espera.setMultiplier(2.0);
        espera.setMaxInterval(4000);
        fabrica.setAdviceChain(RetryInterceptorBuilder.stateless()
                .retryPolicy(politicaReintentos(INTENTOS)).backOffPolicy(espera)
                .recoverer(new RejectAndDontRequeueRecoverer()).build());
        return fabrica;
    }
}
