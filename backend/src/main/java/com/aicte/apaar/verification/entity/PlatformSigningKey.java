package com.aicte.apaar.verification.entity;

import com.aicte.apaar.common.crypto.AesGcmAttributeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/**
 * Persists the platform RS256 JWK keypair so issued verifiable credentials
 * remain cryptographically valid across backend restarts and redeployments.
 */
@Entity
@Table(name = "platform_signing_keys")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformSigningKey {

    @Id
    @Column(name = "key_id", nullable = false, length = 100)
    private String keyId;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "jwk_json_encrypted", nullable = false, columnDefinition = "TEXT")
    private String jwkJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }
}
