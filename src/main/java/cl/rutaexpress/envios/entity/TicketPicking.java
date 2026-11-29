package cl.rutaexpress.envios.entity;

import cl.rutaexpress.envios.exception.TicketPickingEstadoInvalidoException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.LocalDateTime;

@Entity
@Table(name = "TICKETS_PICKING", schema = "USER_ENVIOS")
public class TicketPicking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "envio_id", nullable = false, unique = true)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Envio envio;

    @Column(name = "zona_picking", length = 20, nullable = false)
    private ZonaPicking zonaPicking;

    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, nullable = false)
    private EstadoTicketPicking estado;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_generacion")
    private LocalDateTime fechaGeneracion;

    @Column(name = "fecha_preparacion")
    private LocalDateTime fechaPreparacion;

    @Column(name = "preparado_por_oid", length = 36)
    private String preparadoPorOid;

    @Column(name = "preparado_por_email", length = 254)
    private String preparadoPorEmail;

    public TicketPicking() {}

    public static TicketPicking pendiente(Envio envio, ZonaPicking zona, LocalDateTime ahora) {
        TicketPicking t = new TicketPicking();
        t.envio = envio;
        t.zonaPicking = zona;
        t.estado = EstadoTicketPicking.PENDIENTE;
        t.fechaCreacion = ahora;
        return t;
    }

    /** Devuelve false si ya estaba GENERADO o PREPARADO (evento duplicado). */
    public boolean marcarGenerado(LocalDateTime ahora) {
        if (estado != EstadoTicketPicking.PENDIENTE) return false;
        estado = EstadoTicketPicking.GENERADO;
        fechaGeneracion = ahora;
        return true;
    }

    public void marcarPreparado(String oid, String email, LocalDateTime ahora) {
        if (estado != EstadoTicketPicking.GENERADO) {
            throw new TicketPickingEstadoInvalidoException(id, estado);
        }
        estado = EstadoTicketPicking.PREPARADO;
        fechaPreparacion = ahora;
        preparadoPorOid = oid;
        preparadoPorEmail = email;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Envio getEnvio() {
        return envio;
    }

    public void setEnvio(Envio envio) {
        this.envio = envio;
    }

    public ZonaPicking getZonaPicking() {
        return zonaPicking;
    }

    public void setZonaPicking(ZonaPicking zonaPicking) {
        this.zonaPicking = zonaPicking;
    }

    public EstadoTicketPicking getEstado() {
        return estado;
    }

    public void setEstado(EstadoTicketPicking estado) {
        this.estado = estado;
    }

    public LocalDateTime getFechaCreacion() {
        return fechaCreacion;
    }

    public void setFechaCreacion(LocalDateTime fechaCreacion) {
        this.fechaCreacion = fechaCreacion;
    }

    public LocalDateTime getFechaGeneracion() {
        return fechaGeneracion;
    }

    public void setFechaGeneracion(LocalDateTime fechaGeneracion) {
        this.fechaGeneracion = fechaGeneracion;
    }

    public LocalDateTime getFechaPreparacion() {
        return fechaPreparacion;
    }

    public void setFechaPreparacion(LocalDateTime fechaPreparacion) {
        this.fechaPreparacion = fechaPreparacion;
    }

    public String getPreparadoPorOid() {
        return preparadoPorOid;
    }

    public void setPreparadoPorOid(String preparadoPorOid) {
        this.preparadoPorOid = preparadoPorOid;
    }

    public String getPreparadoPorEmail() {
        return preparadoPorEmail;
    }

    public void setPreparadoPorEmail(String preparadoPorEmail) {
        this.preparadoPorEmail = preparadoPorEmail;
    }
}
