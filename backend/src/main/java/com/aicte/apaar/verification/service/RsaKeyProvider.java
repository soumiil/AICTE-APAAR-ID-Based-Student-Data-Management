package com.aicte.apaar.verification.service;

import com.aicte.apaar.verification.entity.PlatformSigningKey;
import com.aicte.apaar.verification.repository.PlatformSigningKeyRepository;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.DependsOn;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Manages the RS256 RSA keypair used by Nimbus JOSE+JWT to sign and verify verifiable academic credentials.
 * Loads a configured JWK if provided, otherwise persists/reloads the keypair in PostgreSQL (encrypted at rest)
 * so issued JWS credentials remain valid across server restarts and redeployments.
 */
@Slf4j
@Component
@DependsOn("cryptoKeyProvider")
public class RsaKeyProvider {

    public static final String DEFAULT_KEY_ID = "aicte-apaar-rs256-key-1";

    private final PlatformSigningKeyRepository signingKeyRepository;

    @Value("${app.security.jws.rsa-jwk-json:}")
    private String configuredJwkJson;

    private RSAKey rsaKey;
    private JWSSigner signer;
    private JWSVerifier verifier;

    public RsaKeyProvider() {
        this.signingKeyRepository = null;
    }

    @Autowired
    public RsaKeyProvider(PlatformSigningKeyRepository signingKeyRepository) {
        this.signingKeyRepository = signingKeyRepository;
    }

    @PostConstruct
    public void init() {
        ensureInitialized();
    }

    private synchronized void ensureInitialized() {
        if (rsaKey != null) {
            return;
        }
        try {
            RSAKey resolved = resolveOrCreateKey();
            this.rsaKey = resolved;
            this.signer = new RSASSASigner(resolved);
            this.verifier = new RSASSAVerifier(resolved.toRSAPublicKey());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize RSA-2048 JWS keypair", ex);
        }
    }

    private RSAKey resolveOrCreateKey() throws Exception {
        if (configuredJwkJson != null && !configuredJwkJson.isBlank()) {
            log.info("Initializing RS256 JWS keypair from app.security.jws.rsa-jwk-json");
            return RSAKey.parse(configuredJwkJson.trim());
        }

        if (signingKeyRepository != null) {
            Optional<PlatformSigningKey> existing = signingKeyRepository.findById(DEFAULT_KEY_ID);
            if (existing.isPresent()) {
                log.info("Loaded persisted RS256 JWS keypair (keyId={}) from database", DEFAULT_KEY_ID);
                return RSAKey.parse(existing.get().getJwkJson());
            }

            RSAKey generated = new RSAKeyGenerator(2048)
                    .keyID(DEFAULT_KEY_ID)
                    .generate();
            try {
                signingKeyRepository.save(PlatformSigningKey.builder()
                        .keyId(DEFAULT_KEY_ID)
                        .jwkJson(generated.toJSONString())
                        .build());
                log.info("Generated and persisted new RS256 JWS keypair (keyId={})", DEFAULT_KEY_ID);
                return generated;
            } catch (DataIntegrityViolationException race) {
                return signingKeyRepository.findById(DEFAULT_KEY_ID)
                        .map(k -> {
                            try {
                                return RSAKey.parse(k.getJwkJson());
                            } catch (Exception parseEx) {
                                throw new IllegalStateException("Failed to parse persisted JWK after race", parseEx);
                            }
                        })
                        .orElseThrow(() -> race);
            }
        }

        return new RSAKeyGenerator(2048)
                .keyID(DEFAULT_KEY_ID)
                .generate();
    }

    public String getKeyId() {
        ensureInitialized();
        return rsaKey.getKeyID();
    }

    public JWSSigner getSigner() {
        ensureInitialized();
        return signer;
    }

    public JWSVerifier getVerifier() {
        ensureInitialized();
        return verifier;
    }

    public String getPublicJwkJson() {
        ensureInitialized();
        return rsaKey.toPublicJWK().toJSONString();
    }
}
