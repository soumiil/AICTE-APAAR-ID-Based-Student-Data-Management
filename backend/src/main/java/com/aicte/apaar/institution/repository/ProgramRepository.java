package com.aicte.apaar.institution.repository;

import com.aicte.apaar.institution.entity.Program;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProgramRepository extends JpaRepository<Program, UUID> {

    List<Program> findByInstitutionId(UUID institutionId);

    Optional<Program> findByInstitutionIdAndProgramCodeAndAcademicYear(
            UUID institutionId,
            String programCode,
            String academicYear
    );
}
