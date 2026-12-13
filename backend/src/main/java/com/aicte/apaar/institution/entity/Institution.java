package com.aicte.apaar.institution.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "institutions",
        indexes = {
                @Index(name = "idx_inst_aicte_id", columnList = "aicte_permanent_id", unique = true),
                @Index(name = "idx_inst_state", columnList = "state"),
                @Index(name = "idx_inst_university", columnList = "university_name")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Institution {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "aicte_permanent_id", nullable = false, unique = true, length = 40)
    private String aictePermanentId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Column(name = "state", nullable = false, length = 80)
    private String state;

    @Column(name = "district", nullable = false, length = 80)
    private String district;

    @Column(name = "university_name", nullable = false, length = 180)
    private String universityName;

    @Column(name = "institution_type", nullable = false, length = 60)
    private String institutionType;

    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private String status = "ACTIVE";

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
