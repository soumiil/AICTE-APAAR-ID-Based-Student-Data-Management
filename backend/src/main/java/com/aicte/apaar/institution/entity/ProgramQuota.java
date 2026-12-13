package com.aicte.apaar.institution.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(
        name = "program_quotas",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_quota_program_type", columnNames = {"program_id", "quota_type"})
        },
        indexes = {
                @Index(name = "idx_quota_program", columnList = "program_id")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProgramQuota {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "program_id", nullable = false)
    private UUID programId;

    @Enumerated(EnumType.STRING)
    @Column(name = "quota_type", nullable = false, length = 20)
    private QuotaType quotaType;

    @Column(name = "sanctioned_seats", nullable = false)
    private Integer sanctionedSeats;

    @Column(name = "filled_seats", nullable = false)
    @Builder.Default
    private Integer filledSeats = 0;

    @Version
    @Column(name = "version")
    private Long version;
}
