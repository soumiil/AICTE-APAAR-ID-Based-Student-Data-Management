package com.aicte.apaar.student.entity;

import com.aicte.apaar.common.crypto.AesGcmAttributeConverter;
import com.aicte.apaar.common.crypto.LocalDateAesGcmAttributeConverter;
import com.aicte.apaar.institution.entity.QuotaType;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(
        name = "student_records",
        indexes = {
                @Index(name = "idx_student_apaar_blind", columnList = "apaar_id_blind_index"),
                @Index(name = "idx_student_inst_year", columnList = "institution_id,academic_year"),
                @Index(name = "idx_student_program", columnList = "program_id"),
                @Index(name = "idx_student_status", columnList = "enrollment_status"),
                @Index(name = "idx_student_norm_name", columnList = "normalized_name")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StudentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "institution_id", nullable = false)
    private UUID institutionId;

    @Column(name = "program_id", nullable = false)
    private UUID programId;

    @Column(name = "academic_year", nullable = false, length = 20)
    private String academicYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "quota_type", nullable = false, length = 20)
    private QuotaType quotaType;

    @Column(name = "roll_number", length = 60)
    private String rollNumber;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "apaar_id_encrypted", nullable = false, length = 256)
    private String apaarId;

    @Column(name = "apaar_id_blind_index", nullable = false, length = 64)
    private String apaarIdBlindIndex;

    @Column(name = "full_name", nullable = false, length = 150)
    private String fullName;

    @Column(name = "normalized_name", nullable = false, length = 150)
    private String normalizedName;

    @Convert(converter = LocalDateAesGcmAttributeConverter.class)
    @Column(name = "dob_encrypted", nullable = false, length = 256)
    private LocalDate dateOfBirth;

    @Column(name = "gender", nullable = false, length = 20)
    private String gender;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "email_encrypted", length = 512)
    private String email;

    @Column(name = "email_blind_index", length = 64)
    private String emailBlindIndex;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "phone_encrypted", length = 256)
    private String phone;

    @Column(name = "phone_blind_index", length = 64)
    private String phoneBlindIndex;

    @Convert(converter = AesGcmAttributeConverter.class)
    @Column(name = "address_encrypted", length = 1024)
    private String address;

    @Column(name = "domicile_state", length = 80)
    private String domicileState;

    @Column(name = "nationality", nullable = false, length = 60)
    @Builder.Default
    private String nationality = "INDIAN";

    @Enumerated(EnumType.STRING)
    @Column(name = "enrollment_status", nullable = false, length = 40)
    private EnrollmentStatus enrollmentStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "ingestion_source", nullable = false, length = 30)
    private IngestionSource ingestionSource;

    @Column(name = "submitted_by_user_id")
    private UUID submittedByUserId;

    @Column(name = "approved_by_user_id")
    private UUID approvedByUserId;

    @Column(name = "batch_job_id")
    private UUID batchJobId;

    @Column(name = "validation_summary", columnDefinition = "TEXT")
    private String validationSummary;

    @Column(name = "verified_at")
    private Instant verifiedAt;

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
