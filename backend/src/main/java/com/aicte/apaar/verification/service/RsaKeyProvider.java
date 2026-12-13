package com.aicte.apaar.verification.service;

import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

/**
 * Manages the RS256 RSA keypair used by Nimbus JOSE+JWT to sign and verify verifiable academic credentials.
 */
@Component
public class RsaKeyProvider {

    private RSAKey rsaKey;
    private JWSSigner signer;
    private JWSVerifier verifier;

    @PostConstruct
    public void init() {
        ensureInitialized();
    }

    private synchronized void ensureInitialized() {
        if (rsaKey != null) {
            return;
        }
        try {
            this.rsaKey = new RSAKeyGenerator(2048)
                    .keyID("aicte-apaar-rs256-key-1")
                    .generate();
            this.signer = new RSASSASigner(rsaKey);
            this.verifier = new RSASSAVerifier(rsaKey.toRSAPublicKey());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to initialize RSA-2048 JWS keypair", ex);
        }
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
