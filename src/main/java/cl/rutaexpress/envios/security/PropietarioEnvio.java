package cl.rutaexpress.envios.security;

/** Datos minimos para decidir de quien es un envio. El correo ya esta normalizado en la base de datos. */
public record PropietarioEnvio(String oid, String correo) {
}
