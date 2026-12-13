package com.aicte.apaar.common.crypto;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Holds cryptographic keys for AES-256-GCM field encryption and HMAC-SHA256 blind indexing.
 * Exposes a static reference so Hibernate-instantiated AttributeConverters always resolve the active key.
 */
@Component
public class CryptoKeyProvider {

    private static volatile SecretKey activeAesKey;
    private static volatile byte[] activeBlindIndexKey;

    @Value("${app.security.crypto.aes-key-hex:41494354455f41504141525f32363236335f4145533235365f47434d5f4b4559}")
    private String aesKeyHex;

    @Value("${app.security.crypto.blind-index-secret:AICTE_APAAR_26263_BLIND_INDEX_HMAC_PEPPER_KEY}")
    private String blindIndexSecret;

    @PostConstruct
    public void init() {
        byte[] keyBytes = deriveAesKeyBytes(aesKeyHex);
        activeAesKey = new SecretKeySpec(keyBytes, "AES");
        activeBlindIndexKey = blindIndexSecret.getBytes(StandardCharsets.UTF_8);
    }

    public static SecretKey getAesKey() {
        if (activeAesKey == null) {
            byte[] fallback = deriveAesKeyBytes("41494354455f41504141525f32363236335f4145533235365f47434d5f4b4559");
            activeAesKey = new SecretKeySpec(fallback, "AES");
        }
        return activeAesKey;
    }

    public static byte[] getBlindIndexKey() {
        if (activeBlindIndexKey == null) {
            activeBlindIndexKey = "AICTE_APAAR_26263_BLIND_INDEX_HMAC_PEPPER_KEY".getBytes(StandardCharsets.UTF_8);
        }
        return activeBlindIndexKey;
    }

    private static byte[] deriveAesKeyBytes(String configuredHex) {
        try {
            if (configuredHex != null && configuredHex.matches("^[0-9a-fA-F]{64}$")) {
                return HexFormat.of().parseHex(configuredHex);
            }
            MessageDigest sha256 = MessageDigest.getInstance("SHA-256");
            return sha256.digest((configuredHex == null ? "" : configuredHex).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize AES-256 key", ex);
        }
    }
}
