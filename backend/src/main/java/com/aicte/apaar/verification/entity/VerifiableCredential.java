package com.aicte.apaar.verification.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "verifiable_credentials",
        indexes = {
                @Index(name = "idx_vc_hash", columnList = "credential_hash", unique = true),
                @Index(name = "idx_vc_apaar_blind", columnList = "apaar_id_blind_index"),
                @Index(name = "idx_vc_student_record", columnList = "student_record_id")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VerifiableCredential {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "student_record_id", nullable = false)
    private UUID studentRecordId;

    @Column(name = "apaar_id_blind_index", nullable = false, length = 64)
    private String apaarIdBlindIndex;

    @Column(name = "credential_hash", nullable = false, unique = true, length = 64)
    private String credentialHash;

    @Column(name = "jws_token", nullable = false, columnDefinition = "TEXT")
    private String jwsToken;

    @Column(name = "issued_at", nullable = false)
    private Instant issuedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked", nullable = false)
    @Builder.Default
    private boolean revoked = false;
}
