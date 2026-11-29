package cl.rutaexpress.envios;

import cl.rutaexpress.envios.config.TopologiaTicketsConfig;
import cl.rutaexpress.envios.exception.TicketPickingNoEncontradoException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.retry.backoff.NoBackOffPolicy;
import org.springframework.retry.support.RetryTemplate;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReintentosTicketsGeneradosTest {

    private int intentosHasta(Throwable error) {
        RetryTemplate plantilla = new RetryTemplate();
        plantilla.setRetryPolicy(TopologiaTicketsConfig.politicaReintentos(TopologiaTicketsConfig.INTENTOS));
        plantilla.setBackOffPolicy(new NoBackOffPolicy());
        AtomicInteger llamadas = new AtomicInteger();
        assertThrows(Throwable.class, () -> plantilla.execute(ctx -> {
            llamadas.incrementAndGet();
            throw new ListenerExecutionFailedException("fallo", error);
        }));
        return llamadas.get();
    }

    @Test
    @DisplayName("B6: un error permanente no se reintenta")
    void permanenteNoReintenta() {
        assertEquals(1, intentosHasta(new TicketPickingNoEncontradoException(1L)));
        assertEquals(1, intentosHasta(new IllegalArgumentException("codigo distinto")));
        assertEquals(1, intentosHasta(new AmqpRejectAndDontRequeueException("json invalido")));
    }

    @Test
    @DisplayName("B7: un error transitorio se intenta 4 veces")
    void transitorioReintentaCuatroVeces() {
        assertEquals(4, intentosHasta(new PessimisticLockingFailureException("bloqueo")));
        assertEquals(4, intentosHasta(new CannotCreateTransactionException("base caida")));
    }
}
