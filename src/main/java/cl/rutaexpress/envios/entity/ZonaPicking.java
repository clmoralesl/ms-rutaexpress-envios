package cl.rutaexpress.envios.entity;

public enum ZonaPicking {
    ZONA_NORTE("ZONA-NORTE"),
    ZONA_CENTRO("ZONA-CENTRO"),
    ZONA_METRO("ZONA-METRO"),
    ZONA_SUR("ZONA-SUR"),
    ZONA_AUSTRAL("ZONA-AUSTRAL"),
    ZONA_GENERAL("ZONA-GENERAL");

    private final String codigo;

    ZonaPicking(String codigo) {
        this.codigo = codigo;
    }

    public String codigo() {
        return codigo;
    }

    public static ZonaPicking desdeCodigo(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            throw new IllegalArgumentException("El codigo de zona de picking no puede ser nulo ni vacio");
        }
        for (ZonaPicking z : values()) {
            if (z.codigo.equalsIgnoreCase(codigo) || z.name().equalsIgnoreCase(codigo)) {
                return z;
            }
        }
        throw new IllegalArgumentException("Zona de picking desconocida: " + codigo);
    }
}
