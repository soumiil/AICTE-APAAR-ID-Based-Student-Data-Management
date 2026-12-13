package com.aicte.apaar.integration.service;

import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.entity.ProgramLevel;
import com.aicte.apaar.institution.entity.ProgramQuota;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.integration.dto.AicteSyncResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Mock implementation of AICTE Portal bi-directional sync adapter.
 * Pulls synthetic approved institution intake changes and pushes verified seat summaries.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.integrations.aicte.mode", havingValue = "mock", matchIfMissing = true)
public class MockAictePortalSyncService implements AictePortalSyncService {

    private final InstitutionRepository institutionRepository;
    private final ProgramRepository programRepository;
    private final ProgramQuotaRepository programQuotaRepository;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public AicteSyncResponse pullApprovedInstitutionsAndIntakes(String academicYear, UserPrincipal actor) {
        String targetYear = (academicYear == null || academicYear.isBlank()) ? "2026-27" : academicYear.trim();
        List<String> details = new ArrayList<>();
        int instSynced = 0;
        int progSynced = 0;

        String sampleAicteId = "1-9876543210";
        Institution syncedInst = institutionRepository.findByAictePermanentId(sampleAicteId).orElse(null);
        if (syncedInst == null) {
            syncedInst = institutionRepository.save(Institution.builder()
                    .aictePermanentId(sampleAicteId)
                    .name("National Institute of Engineering & Technology, Pune")
                    .state("Maharashtra")
                    .district("Pune")
                    .universityName("Savitribai Phule Pune University")
                    .institutionType("PRIVATE_UNAIDED")
                    .status("ACTIVE")
                    .build());
            instSynced++;
            details.add("Imported approved institution from AICTE Portal: " + syncedInst.getName());
        } else {
            details.add("Verified existing AICTE institution sync: " + syncedInst.getName());
        }

        if (programRepository.findByInstitutionIdAndProgramCodeAndAcademicYear(
                syncedInst.getId(), "BTECH-CSBS", targetYear).isEmpty()) {
            Program prog = programRepository.save(Program.builder()
                    .institutionId(syncedInst.getId())
                    .programCode("BTECH-CSBS")
                    .programName("B.Tech Computer Science & Business Systems")
                    .level(ProgramLevel.UG)
                    .academicYear(targetYear)
                    .approvedIntake(60)
                    .build());
            programQuotaRepository.save(ProgramQuota.builder()
                    .programId(prog.getId())
                    .quotaType(QuotaType.GENERAL)
                    .sanctionedSeats(54)
                    .filledSeats(0)
                    .build());
            programQuotaRepository.save(ProgramQuota.builder()
                    .programId(prog.getId())
                    .quotaType(QuotaType.EWS)
                    .sanctionedSeats(6)
                    .filledSeats(0)
                    .build());
            programQuotaRepository.save(ProgramQuota.builder()
                    .programId(prog.getId())
                    .quotaType(QuotaType.TFW)
                    .sanctionedSeats(3)
                    .filledSeats(0)
                    .build());
            progSynced++;
            details.add("Synced AICTE approved program " + prog.getProgramCode() + " (Intake: 60 + 3 TFW)");
        }

        long totalInstitutions = institutionRepository.count();
        long totalPrograms = programRepository.count();

        if (actor != null) {
            auditLogService.record(
                    actor.getId(),
                    actor.getEmail(),
                    actor.getRole().name(),
                    actor.getInstitutionId(),
                    "AICTE_PORTAL_PULL_SYNC",
                    "INSTITUTION",
                    "ALL",
                    "Pulled AICTE master data for " + targetYear + " (newInst=" + instSynced + ", newProg=" + progSynced + ")"
            );
        }

        return AicteSyncResponse.builder()
                .direction("PULL")
                .academicYear(targetYear)
                .institutionsSynced((int) totalInstitutions)
                .programsSynced((int) totalPrograms)
                .verifiedEnrollmentsPushed(0)
                .status("SUCCESS")
                .message("AICTE Portal master intake sync completed for " + targetYear)
                .details(details)
                .syncedAt(Instant.now())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public AicteSyncResponse pushEnrollmentSummary(UUID institutionId, String academicYear, UserPrincipal actor) {
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found: " + institutionId));

        String targetYear = (academicYear == null || academicYear.isBlank()) ? "2026-27" : academicYear.trim();
        List<Program> programs = programRepository.findByInstitutionId(institutionId).stream()
                .filter(p -> p.getAcademicYear().equalsIgnoreCase(targetYear))
                .toList();

        List<UUID> programIds = programs.stream().map(Program::getId).toList();
        List<ProgramQuota> quotas = programIds.isEmpty() ? List.of() : programQuotaRepository.findByProgramIdIn(programIds);

        int totalFilled = quotas.stream().mapToInt(ProgramQuota::getFilledSeats).sum();
        int totalSanctioned = quotas.stream().mapToInt(ProgramQuota::getSanctionedSeats).sum();

        List<String> details = List.of(
                "Institution: " + institution.getName() + " (" + institution.getAictePermanentId() + ")",
                "Programs covered: " + programs.size(),
                "Verified seats pushed: " + totalFilled + " / " + totalSanctioned
        );

        if (actor != null) {
            auditLogService.record(
                    actor.getId(),
                    actor.getEmail(),
                    actor.getRole().name(),
                    institutionId,
                    "AICTE_PORTAL_PUSH_SYNC",
                    "INSTITUTION",
                    institutionId.toString(),
                    "Pushed verified enrollment summary (" + totalFilled + " verified seats) to AICTE Portal"
            );
        }

        return AicteSyncResponse.builder()
                .direction("PUSH")
                .academicYear(targetYear)
                .institutionsSynced(1)
                .programsSynced(programs.size())
                .verifiedEnrollmentsPushed(totalFilled)
                .status("SUCCESS")
                .message("Enrollment summary pushed to AICTE Portal successfully")
                .details(details)
                .syncedAt(Instant.now())
                .build();
    }
}
