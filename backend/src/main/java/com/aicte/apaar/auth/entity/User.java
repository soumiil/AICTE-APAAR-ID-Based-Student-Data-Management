package com.aicte.apaar.auth.entity;

import com.aicte.apaar.common.crypto.AesGcmAttributeConverter;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "users",
        indexes = {
                @Index(name = "idx_users_email_blind", columnList = "email_blind_index", unique = true),
                @Index(name = "idx_users_apaar_blind", columnList = "apaar_id_blind_index"),
                @Index(name = "idx_users_institution", columnList = "institution_id"),
                @Index(name = "idx_users_role", columnList = "role")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "email_encrypted", nullable = false, length = 512)
    private String email;

    @Column(name = "email_blind_index", nullable = false, unique = true, length = 64)
    private String emailBlindIndex;

    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "phone_encrypted", length = 256)
    private String phone;

    @Column(name = "phone_blind_index", length = 64)
    private String phoneBlindIndex;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 40)
    private Role role;

    @Column(name = "institution_id")
    private UUID institutionId;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "apaar_id_encrypted", length = 256)
    private String apaarId;

    @Column(name = "apaar_id_blind_index", length = 64)
    private String apaarIdBlindIndex;

    @Column(name = "organization_name", length = 180)
    private String organizationName;

    @Column(name = "mfa_enabled", nullable = false)
    @Builder.Default
    private boolean mfaEnabled = false;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "mfa_secret_encrypted", length = 256)
    private String mfaSecret;

    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}
