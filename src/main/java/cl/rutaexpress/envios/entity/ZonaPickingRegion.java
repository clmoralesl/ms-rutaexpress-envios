package cl.rutaexpress.envios.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "ZONA_PICKING_REGION", schema = "USER_ENVIOS")
public class ZonaPickingRegion {

    @Id
    @Column(name = "id_region")
    private Integer idRegion;

    @Column(name = "zona_picking", length = 20, nullable = false)
    private ZonaPicking zonaPicking;

    public ZonaPickingRegion() {}

    public ZonaPickingRegion(Integer idRegion, ZonaPicking zonaPicking) {
        this.idRegion = idRegion;
        this.zonaPicking = zonaPicking;
    }

    public Integer getIdRegion() {
        return idRegion;
    }

    public void setIdRegion(Integer idRegion) {
        this.idRegion = idRegion;
    }

    public ZonaPicking getZonaPicking() {
        return zonaPicking;
    }

    public void setZonaPicking(ZonaPicking zonaPicking) {
        this.zonaPicking = zonaPicking;
    }
}
