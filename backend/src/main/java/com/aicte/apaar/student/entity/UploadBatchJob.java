package com.aicte.apaar.student.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "upload_batches",
        indexes = {
                @Index(name = "idx_batch_institution", columnList = "institution_id"),
                @Index(name = "idx_batch_idempotency", columnList = "idempotency_key", unique = true)
        }
)
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UploadBatchJob {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "institution_id", nullable = false)
    private UUID institutionId;

    @Column(name = "uploaded_by_user_id")
    private UUID uploadedByUserId;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "source_type", nullable = false, length = 30)
    private String sourceType; // CSV, XLSX, ERP_WEBHOOK

    @Column(name = "idempotency_key", unique = true, length = 120)
    private String idempotencyKey;

    @Column(name = "status", nullable = false, length = 40)
    private String status; // PROCESSING, COMPLETED, COMPLETED_WITH_ERRORS, FAILED

    @Column(name = "total_rows", nullable = false)
    @Builder.Default
    private int totalRows = 0;

    @Column(name = "valid_rows", nullable = false)
    @Builder.Default
    private int validRows = 0;

    @Column(name = "invalid_rows", nullable = false)
    @Builder.Default
    private int invalidRows = 0;

    @Column(name = "warning_rows", nullable = false)
    @Builder.Default
    private int warningRows = 0;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;
}
