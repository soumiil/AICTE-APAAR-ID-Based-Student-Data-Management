package com.aicte.apaar.analytics.repository;

import com.aicte.apaar.analytics.entity.AnomalyAlert;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AnomalyAlertRepository extends JpaRepository<AnomalyAlert, UUID> {

    List<AnomalyAlert> findByInstitutionIdOrderByDetectedAtDesc(UUID institutionId);

    List<AnomalyAlert> findByResolvedFalseOrderByDetectedAtDesc();

    List<AnomalyAlert> findAllByOrderByDetectedAtDesc();

    boolean existsByInstitutionIdAndAcademicYearAndAlertTypeAndResolvedFalse(
            UUID institutionId,
            String academicYear,
            String alertType
    );
}
