package com.aicte.apaar.student.repository;

import com.aicte.apaar.student.entity.UploadBatchError;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface UploadBatchErrorRepository extends JpaRepository<UploadBatchError, UUID> {

    List<UploadBatchError> findByBatchJobIdOrderByRowNumberAsc(UUID batchJobId);
}
