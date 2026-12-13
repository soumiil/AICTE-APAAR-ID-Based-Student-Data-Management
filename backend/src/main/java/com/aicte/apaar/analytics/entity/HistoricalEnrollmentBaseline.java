package com.aicte.apaar.analytics.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(
        name = "historical_enrollment_baselines",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_hist_inst_year", columnNames = {"institution_id", "academic_year"})
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HistoricalEnrollmentBaseline {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "institution_id", nullable = false)
    private UUID institutionId;

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear;

    @Column(name = "verified_enrollments", nullable = false)
    private Integer verifiedEnrollments;
}
