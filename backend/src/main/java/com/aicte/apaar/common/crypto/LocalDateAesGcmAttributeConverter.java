package com.aicte.apaar.common.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.time.LocalDate;

/**
 * Encrypts LocalDate PII (such as Date of Birth) at rest using AES-256-GCM.
 */
@Converter
public class LocalDateAesGcmAttributeConverter implements AttributeConverter<LocalDate, String> {

    private final AesGcmAttributeConverter delegate = new AesGcmAttributeConverter();

    @Override
    public String convertToDatabaseColumn(LocalDate attribute) {
        if (attribute == null) {
            return null;
        }
        return delegate.convertToDatabaseColumn(attribute.toString());
    }

    @Override
    public LocalDate convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isBlank()) {
            return null;
        }
        String decrypted = delegate.convertToEntityAttribute(dbData);
        return LocalDate.parse(decrypted);
    }
}
