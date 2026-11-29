package cl.rutaexpress.envios.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

@Converter(autoApply = true)
public class ZonaPickingConverter implements AttributeConverter<ZonaPicking, String> {

    @Override
    public String convertToDatabaseColumn(ZonaPicking attribute) {
        return attribute != null ? attribute.codigo() : null;
    }

    @Override
    public ZonaPicking convertToEntityAttribute(String dbData) {
        return dbData != null ? ZonaPicking.desdeCodigo(dbData) : null;
    }
}
