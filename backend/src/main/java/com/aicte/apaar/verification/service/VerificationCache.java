package com.aicte.apaar.verification.service;

import com.aicte.apaar.verification.dto.VerificationResultResponse;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Low-latency in-memory verification cache enabling sub-500ms external verification responses.
 * Automatically invalidated whenever a student revokes or grants DPDP consent.
 */
@Component
public class VerificationCache {

    private record CacheEntry(VerificationResultResponse payload, Instant expiresAt) {}

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    public VerificationResultResponse get(String cacheKey) {
        CacheEntry entry = cache.get(cacheKey);
        if (entry == null) {
            return null;
        }
        if (entry.expiresAt().isBefore(Instant.now())) {
            cache.remove(cacheKey);
            return null;
        }
        return entry.payload();
    }

    public void put(String cacheKey, VerificationResultResponse response, Instant ttlExpiry) {
        Instant cappedExpiry = Instant.now().plusSeconds(120);
        Instant effective = ttlExpiry != null && ttlExpiry.isBefore(cappedExpiry) ? ttlExpiry : cappedExpiry;
        cache.put(cacheKey, new CacheEntry(response, effective));
    }

    public void invalidateAll() {
        cache.clear();
    }
}
