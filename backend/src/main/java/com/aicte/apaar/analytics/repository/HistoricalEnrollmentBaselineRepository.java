package com.aicte.apaar.analytics.repository;

import com.aicte.apaar.analytics.entity.HistoricalEnrollmentBaseline;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HistoricalEnrollmentBaselineRepository extends JpaRepository<HistoricalEnrollmentBaseline, UUID> {

    List<HistoricalEnrollmentBaseline> findByInstitutionIdOrderByAcademicYearAsc(UUID institutionId);

    Optional<HistoricalEnrollmentBaseline> findByInstitutionIdAndAcademicYear(UUID institutionId, String academicYear);
}
