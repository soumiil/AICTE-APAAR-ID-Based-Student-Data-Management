package com.aicte.apaar.student.repository;

import com.aicte.apaar.student.entity.UploadBatchJob;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UploadBatchJobRepository extends JpaRepository<UploadBatchJob, UUID> {

    List<UploadBatchJob> findByInstitutionIdOrderByStartedAtDesc(UUID institutionId);

    Optional<UploadBatchJob> findByIdempotencyKey(String idempotencyKey);
}
