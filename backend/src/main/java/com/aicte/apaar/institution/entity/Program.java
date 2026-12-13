package com.aicte.apaar.institution.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "programs",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_program_inst_code_year",
                        columnNames = {"institution_id", "program_code", "academic_year"}
                )
        },
        indexes = {
                @Index(name = "idx_program_institution", columnList = "institution_id"),
                @Index(name = "idx_program_year", columnList = "academic_year")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Program {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "institution_id", nullable = false)
    private UUID institutionId;

    @Column(name = "program_code", nullable = false, length = 40)
    private String programCode;

    @Column(name = "program_name", nullable = false, length = 180)
    private String programName;

    @Enumerated(EnumType.STRING)
    @Column(name = "level", nullable = false, length = 20)
    private ProgramLevel level;

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear;

    @Column(name = "approved_intake", nullable = false)
    private Integer approvedIntake;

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
