package com.aicte.apaar.student.repository;

import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.StudentRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface StudentRecordRepository extends JpaRepository<StudentRecord, UUID> {

    List<StudentRecord> findByApaarIdBlindIndexOrderByCreatedAtDesc(String apaarIdBlindIndex);

    Optional<StudentRecord> findFirstByApaarIdBlindIndexAndEnrollmentStatusOrderByVerifiedAtDesc(
            String apaarIdBlindIndex,
            EnrollmentStatus status
    );

    List<StudentRecord> findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(
            String apaarIdBlindIndex,
            String academicYear,
            Collection<EnrollmentStatus> statuses
    );

    List<StudentRecord> findByInstitutionIdAndProgramIdAndEnrollmentStatusIn(
            UUID institutionId,
            UUID programId,
            Collection<EnrollmentStatus> statuses
    );

    List<StudentRecord> findBySubmittedByUserIdOrderByCreatedAtDesc(UUID userId);

    List<StudentRecord> findByInstitutionIdOrderByCreatedAtDesc(UUID institutionId);

    List<StudentRecord> findByInstitutionIdAndEnrollmentStatusOrderByCreatedAtDesc(
            UUID institutionId,
            EnrollmentStatus status
    );

    long countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
            UUID institutionId,
            String academicYear,
            EnrollmentStatus status
    );

    long countByEnrollmentStatus(EnrollmentStatus status);
}
