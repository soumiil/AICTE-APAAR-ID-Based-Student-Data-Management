package com.aicte.apaar.institution.repository;

import com.aicte.apaar.institution.entity.Institution;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface InstitutionRepository extends JpaRepository<Institution, UUID> {

    Optional<Institution> findByAictePermanentId(String aictePermanentId);

    boolean existsByAictePermanentId(String aictePermanentId);

    List<Institution> findByStateIgnoreCase(String state);
}
