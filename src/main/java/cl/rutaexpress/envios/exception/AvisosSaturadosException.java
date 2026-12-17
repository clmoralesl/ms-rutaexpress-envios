package cl.rutaexpress.envios.exception;

public class AvisosSaturadosException extends RuntimeException {
    public AvisosSaturadosException() {
        super("Demasiadas consultas de avisos en espera; intente nuevamente en unos instantes");
    }
}
