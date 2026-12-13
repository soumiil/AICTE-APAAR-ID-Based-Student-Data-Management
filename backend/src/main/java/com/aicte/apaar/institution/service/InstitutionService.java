package com.aicte.apaar.institution.service;

import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ConflictException;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.institution.dto.InstitutionRequest;
import com.aicte.apaar.institution.dto.ProgramRequest;
import com.aicte.apaar.institution.dto.ProgramResponse;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.entity.ProgramQuota;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
@RequiredArgsConstructor
public class InstitutionService {

    private final InstitutionRepository institutionRepository;
    private final ProgramRepository programRepository;
    private final ProgramQuotaRepository programQuotaRepository;
    private final AuditLogService auditLogService;

    @Transactional(readOnly = true)
    public List<Institution> listAllInstitutions() {
        return institutionRepository.findAll();
    }

    @Transactional(readOnly = true)
    public Institution getInstitution(UUID id) {
        return institutionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found: " + id));
    }

    @Transactional
    public Institution createInstitution(InstitutionRequest request, UserPrincipal actor) {
        String aicteId = request.getAictePermanentId().trim();
        if (institutionRepository.existsByAictePermanentId(aicteId)) {
            throw new ConflictException("Institution with AICTE Permanent ID already exists: " + aicteId);
        }

        Institution institution = Institution.builder()
                .aictePermanentId(aicteId)
                .name(request.getName().trim())
                .state(request.getState().trim())
                .district(request.getDistrict().trim())
                .universityName(request.getUniversityName().trim())
                .institutionType(request.getInstitutionType().trim())
                .status(request.getStatus() != null && !request.getStatus().isBlank() ? request.getStatus().trim() : "ACTIVE")
                .build();

        Institution saved = institutionRepository.save(institution);
        recordAudit(actor, "INSTITUTION_CREATED", "INSTITUTION", saved.getId().toString(),
                "Created institution " + saved.getAictePermanentId() + " - " + saved.getName(), saved.getId());
        return saved;
    }

    @Transactional
    public Institution updateInstitution(UUID id, InstitutionRequest request, UserPrincipal actor) {
        Institution existing = getInstitution(id);
        existing.setName(request.getName().trim());
        existing.setState(request.getState().trim());
        existing.setDistrict(request.getDistrict().trim());
        existing.setUniversityName(request.getUniversityName().trim());
        existing.setInstitutionType(request.getInstitutionType().trim());
        if (request.getStatus() != null && !request.getStatus().isBlank()) {
            existing.setStatus(request.getStatus().trim());
        }

        Institution saved = institutionRepository.save(existing);
        recordAudit(actor, "INSTITUTION_UPDATED", "INSTITUTION", saved.getId().toString(),
                "Updated institution " + saved.getAictePermanentId(), saved.getId());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<ProgramResponse> listPrograms(UUID institutionId) {
        getInstitution(institutionId);
        List<Program> programs = programRepository.findByInstitutionId(institutionId);
        if (programs.isEmpty()) {
            return List.of();
        }
        List<UUID> programIds = programs.stream().map(Program::getId).toList();
        List<ProgramQuota> allQuotas = programQuotaRepository.findByProgramIdIn(programIds);

        Map<UUID, List<ProgramQuota>> quotasByProgram = new HashMap<>();
        for (ProgramQuota q : allQuotas) {
            quotasByProgram.computeIfAbsent(q.getProgramId(), k -> new ArrayList<>()).add(q);
        }

        return programs.stream()
                .map(p -> toProgramResponse(p, quotasByProgram.getOrDefault(p.getId(), List.of())))
                .toList();
    }

    @Transactional
    public ProgramResponse createProgram(UUID institutionId, ProgramRequest request, UserPrincipal actor) {
        getInstitution(institutionId);
        String code = request.getProgramCode().trim().toUpperCase(Locale.ROOT);
        String year = request.getAcademicYear().trim();

        if (programRepository.findByInstitutionIdAndProgramCodeAndAcademicYear(institutionId, code, year).isPresent()) {
            throw new ConflictException("Program " + code + " already exists for academic year " + year);
        }

        Program program = Program.builder()
                .institutionId(institutionId)
                .programCode(code)
                .programName(request.getProgramName().trim())
                .level(request.getLevel())
                .academicYear(year)
                .approvedIntake(request.getApprovedIntake())
                .build();
        Program savedProgram = programRepository.save(program);

        List<ProgramQuota> savedQuotas = upsertQuotasInternal(savedProgram, request.getQuotas());
        recordAudit(actor, "PROGRAM_CREATED", "PROGRAM", savedProgram.getId().toString(),
                "Created program " + code + " (" + year + "), intake=" + savedProgram.getApprovedIntake(), institutionId);

        return toProgramResponse(savedProgram, savedQuotas);
    }

    @Transactional
    public ProgramResponse updateProgramQuotas(
            UUID institutionId,
            UUID programId,
            List<ProgramRequest.QuotaAllocationDto> quotas,
            UserPrincipal actor
    ) {
        Program program = programRepository.findById(programId)
                .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + programId));
        if (!program.getInstitutionId().equals(institutionId)) {
            throw new BadRequestException("Program does not belong to institution " + institutionId);
        }

        List<ProgramQuota> updated = upsertQuotasInternal(program, quotas);
        recordAudit(actor, "PROGRAM_QUOTAS_UPDATED", "PROGRAM", programId.toString(),
                "Updated quota allocations for program " + program.getProgramCode(), institutionId);

        return toProgramResponse(program, updated);
    }

    private List<ProgramQuota> upsertQuotasInternal(
            Program program,
            List<ProgramRequest.QuotaAllocationDto> requestedQuotas
    ) {
        if (requestedQuotas == null || requestedQuotas.isEmpty()) {
            ProgramQuota general = ProgramQuota.builder()
                    .programId(program.getId())
                    .quotaType(QuotaType.GENERAL)
                    .sanctionedSeats(program.getApprovedIntake())
                    .filledSeats(0)
                    .build();
            return List.of(programQuotaRepository.save(general));
        }

        List<ProgramQuota> result = new ArrayList<>();
        for (ProgramRequest.QuotaAllocationDto dto : requestedQuotas) {
            ProgramQuota quota = programQuotaRepository
                    .findByProgramIdAndQuotaType(program.getId(), dto.getQuotaType())
                    .orElse(ProgramQuota.builder()
                            .programId(program.getId())
                            .quotaType(dto.getQuotaType())
                            .filledSeats(0)
                            .build());
            if (dto.getSanctionedSeats() < quota.getFilledSeats()) {
                throw new BadRequestException("Sanctioned seats for " + dto.getQuotaType()
                        + " cannot be less than already filled seats (" + quota.getFilledSeats() + ")");
            }
            quota.setSanctionedSeats(dto.getSanctionedSeats());
            result.add(programQuotaRepository.save(quota));
        }
        return result;
    }

    private ProgramResponse toProgramResponse(Program p, List<ProgramQuota> quotas) {
        List<ProgramResponse.QuotaItem> items = quotas.stream()
                .map(q -> ProgramResponse.QuotaItem.builder()
                        .id(q.getId())
                        .quotaType(q.getQuotaType())
                        .sanctionedSeats(q.getSanctionedSeats())
                        .filledSeats(q.getFilledSeats())
                        .remainingSeats(Math.max(0, q.getSanctionedSeats() - q.getFilledSeats()))
                        .build())
                .sorted(Comparator.comparing(q -> q.getQuotaType().name()))
                .toList();

        return ProgramResponse.builder()
                .id(p.getId())
                .institutionId(p.getInstitutionId())
                .programCode(p.getProgramCode())
                .programName(p.getProgramName())
                .level(p.getLevel())
                .academicYear(p.getAcademicYear())
                .approvedIntake(p.getApprovedIntake())
                .quotas(items)
                .build();
    }

    private void recordAudit(
            UserPrincipal actor,
            String action,
            String entityType,
            String entityId,
            String summary,
            UUID institutionId
    ) {
        if (actor == null) {
            return;
        }
        auditLogService.record(
                actor.getId(),
                actor.getEmail(),
                actor.getRole().name(),
                institutionId,
                action,
                entityType,
                entityId,
                summary
        );
    }
}
