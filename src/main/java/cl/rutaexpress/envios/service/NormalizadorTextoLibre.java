package cl.rutaexpress.envios.service;

import java.text.Normalizer;
import java.util.regex.Pattern;

public final class NormalizadorTextoLibre {
    private static final Pattern NO_PERMITIDOS = Pattern.compile("[\\p{Cc}\\p{Cf}]");

    private NormalizadorTextoLibre() {}

    /** NFC, colapsa espacios en blanco (incluye saltos de linea) y recorta; null si queda vacio. */
    public static String normalizar(String texto) {
        if (texto == null) return null;
        String t = Normalizer.normalize(texto, Normalizer.Form.NFC)
                .replaceAll("[\\s\\u00A0]+", " ").strip();
        return t.isEmpty() ? null : t;
    }

    public static boolean contieneNoPermitidos(String texto) {
        String t = normalizar(texto);
        return t != null && NO_PERMITIDOS.matcher(t).find();
    }
}
