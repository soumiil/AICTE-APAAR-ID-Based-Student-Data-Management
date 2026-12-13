package com.aicte.apaar.verification.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "student_consents",
        indexes = {
                @Index(name = "idx_consent_apaar_blind", columnList = "apaar_id_blind_index"),
                @Index(name = "idx_consent_token", columnList = "consent_token", unique = true),
                @Index(name = "idx_consent_student_user", columnList = "student_user_id")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "student_record_id", nullable = false)
    private UUID studentRecordId;

    @Column(name = "student_user_id")
    private UUID studentUserId;

    @Column(name = "apaar_id_blind_index", nullable = false, length = 64)
    private String apaarIdBlindIndex;

    @Column(name = "verifier_scope", nullable = false, length = 150)
    private String verifierScope; // PUBLIC_QR or specific verifier org

    @Column(name = "allowed_fields", nullable = false, length = 500)
    private String allowedFields; // Comma-separated field keys

    @Column(name = "consent_token", nullable = false, unique = true, length = 100)
    private String consentToken;

    @Column(name = "granted_at", nullable = false)
    private Instant grantedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;
}
