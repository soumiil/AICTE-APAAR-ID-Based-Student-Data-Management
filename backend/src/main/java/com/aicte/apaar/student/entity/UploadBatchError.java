package com.aicte.apaar.student.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

@Entity
@Table(
        name = "upload_batch_errors",
        indexes = {
                @Index(name = "idx_batch_err_job", columnList = "batch_job_id")
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UploadBatchError {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "batch_job_id", nullable = false)
    private UUID batchJobId;

    @Column(name = "row_number", nullable = false)
    private int rowNumber;

    @Column(name = "apaar_id_masked", length = 30)
    private String apaarIdMasked;

    @Column(name = "student_name", length = 150)
    private String studentName;

    @Column(name = "rule_code", nullable = false, length = 60)
    private String ruleCode;

    @Column(name = "severity", nullable = false, length = 20)
    private String severity; // ERROR, WARNING

    @Column(name = "field_name", nullable = false, length = 60)
    private String fieldName;

    @Column(name = "error_message", nullable = false, columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "suggested_fix", columnDefinition = "TEXT")
    private String suggestedFix;
}
