package com.aicte.apaar.institution.repository;

import com.aicte.apaar.institution.entity.ProgramQuota;
import com.aicte.apaar.institution.entity.QuotaType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProgramQuotaRepository extends JpaRepository<ProgramQuota, UUID> {

    List<ProgramQuota> findByProgramId(UUID programId);

    List<ProgramQuota> findByProgramIdIn(List<UUID> programIds);

    Optional<ProgramQuota> findByProgramIdAndQuotaType(UUID programId, QuotaType quotaType);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ProgramQuota q SET q.filledSeats = q.filledSeats + 1 " +
           "WHERE q.programId = :programId AND q.quotaType = :quotaType AND q.filledSeats < q.sanctionedSeats")
    int incrementFilledSeatsIfAvailable(@Param("programId") UUID programId, @Param("quotaType") QuotaType quotaType);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ProgramQuota q SET q.filledSeats = CASE WHEN q.filledSeats > 0 THEN q.filledSeats - 1 ELSE 0 END " +
           "WHERE q.programId = :programId AND q.quotaType = :quotaType")
    int decrementFilledSeats(@Param("programId") UUID programId, @Param("quotaType") QuotaType quotaType);
}
