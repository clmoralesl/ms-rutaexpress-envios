package cl.rutaexpress.envios.validation;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Regla unica del RUT chileno: formato, rango (1 a 99.999.999) y digito verificador modulo 11. */
public final class NormalizadorRut {

    public static final int DIGITOS_MAXIMOS = 8;
    private static final Pattern FORMATO =
            Pattern.compile("^(\\d{1,8}|\\d{1,3}(?:\\.\\d{3}){1,2})-([0-9Kk])$");

    private NormalizadorRut() {
    }

    public static boolean esValido(String rut) {
        return canonico(rut).isPresent();
    }

    /** Devuelve la forma canonica cuerpo-DV; exige un RUT valido (el DTO ya lo valido). */
    public static String normalizar(String rut) {
        return canonico(rut).orElseThrow(() -> new IllegalArgumentException("RUT no valido"));
    }

    static Optional<String> canonico(String rut) {
        if (rut == null) {
            return Optional.empty();
        }
        Matcher m = FORMATO.matcher(rut.strip());
        if (!m.matches()) {
            return Optional.empty();
        }
        String digitos = m.group(1).replace(".", "");
        if (digitos.length() > DIGITOS_MAXIMOS) {
            return Optional.empty();
        }
        long cuerpo = Long.parseLong(digitos);
        if (cuerpo == 0) {
            return Optional.empty();
        }
        char dv = Character.toUpperCase(m.group(2).charAt(0));
        return dv == calcularDv(cuerpo) ? Optional.of(cuerpo + "-" + dv) : Optional.empty();
    }

    static char calcularDv(long cuerpo) {
        int suma = 0;
        int factor = 2;
        for (long n = cuerpo; n > 0; n /= 10) {
            suma += (int) (n % 10) * factor;
            factor = factor == 7 ? 2 : factor + 1;
        }
        int resto = 11 - (suma % 11);
        return resto == 11 ? '0' : resto == 10 ? 'K' : (char) ('0' + resto);
    }
}
