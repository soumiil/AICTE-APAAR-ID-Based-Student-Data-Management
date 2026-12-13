package com.aicte.apaar.audit.repository;

import com.aicte.apaar.audit.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {

    Optional<AuditLog> findTopByOrderBySequenceNumberDesc();

    Optional<AuditLog> findBySequenceNumber(Long sequenceNumber);

    List<AuditLog> findBySequenceNumberBetweenOrderBySequenceNumberAsc(Long fromSeq, Long toSeq);

    Page<AuditLog> findAllByOrderBySequenceNumberDesc(Pageable pageable);

    Page<AuditLog> findByInstitutionIdOrderBySequenceNumberDesc(UUID institutionId, Pageable pageable);

    Page<AuditLog> findByActionTypeOrderBySequenceNumberDesc(String actionType, Pageable pageable);
}
