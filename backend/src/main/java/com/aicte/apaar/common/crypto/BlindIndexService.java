package com.aicte.apaar.common.crypto;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Generates deterministic 64-character SHA-256/HMAC-SHA256 blind indexes for encrypted PII columns
 * so indexed exact-match queries (APAAR ID, email, phone) execute without decrypting rows.
 */
@Service
public class BlindIndexService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    public String computeEmailIndex(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return hmacHex("email:" + email.trim().toLowerCase(Locale.ROOT));
    }

    public String computeApaarIndex(String apaarId) {
        if (apaarId == null || apaarId.isBlank()) {
            return null;
        }
        String normalized = apaarId.replaceAll("[\\s-]+", "").trim();
        return hmacHex("apaar:" + normalized);
    }

    public String computePhoneIndex(String phone) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        String normalized = phone.replaceAll("[^0-9+]", "").trim();
        return hmacHex("phone:" + normalized);
    }

    public String computeGenericIndex(String namespace, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return hmacHex(namespace + ":" + value.trim().toLowerCase(Locale.ROOT));
    }

    private String hmacHex(String input) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(CryptoKeyProvider.getBlindIndexKey(), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute blind index", ex);
        }
    }
}
