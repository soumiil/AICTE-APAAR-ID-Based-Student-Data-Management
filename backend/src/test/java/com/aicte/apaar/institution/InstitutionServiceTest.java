package com.aicte.apaar.institution;

import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ConflictException;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.institution.dto.InstitutionRequest;
import com.aicte.apaar.institution.dto.ProgramRequest;
import com.aicte.apaar.institution.dto.ProgramResponse;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.entity.ProgramLevel;
import com.aicte.apaar.institution.entity.ProgramQuota;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.institution.service.InstitutionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstitutionServiceTest {

    @Mock private InstitutionRepository institutionRepository;
    @Mock private ProgramRepository programRepository;
    @Mock private ProgramQuotaRepository programQuotaRepository;

    private AuditLogService auditLogService;
    private InstitutionService service;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(null, null) {
            @Override
            public AuditLog record(UUID actorId, String actorEmail, String actorRole, UUID institutionId,
                                   String actionType, String entityType, String entityId, String payloadSummary) {
                return null;
            }
        };
        service = new InstitutionService(institutionRepository, programRepository, programQuotaRepository, auditLogService);
    }

    @Test
    void createsInstitutionAndRejectsDuplicateAictePermanentId() {
        InstitutionRequest req = new InstitutionRequest();
        req.setAictePermanentId("1-101001001");
        req.setName("COEP Tech Pune");
        req.setState("Maharashtra");
        req.setDistrict("Pune");
        req.setUniversityName("COEP Tech University");
        req.setInstitutionType("STATE_UNIVERSITY");

        when(institutionRepository.existsByAictePermanentId("1-101001001")).thenReturn(false);
        when(institutionRepository.save(any(Institution.class))).thenAnswer(inv -> {
            Institution inst = inv.getArgument(0);
            inst.setId(UUID.randomUUID());
            return inst;
        });

        Institution created = service.createInstitution(req, null);
        assertEquals("ACTIVE", created.getStatus());
        assertEquals("1-101001001", created.getAictePermanentId());

        when(institutionRepository.existsByAictePermanentId("1-101001001")).thenReturn(true);
        assertThrows(ConflictException.class, () -> service.createInstitution(req, null));
    }

    @Test
    void createsProgramWithQuotasAndRejectsDuplicateProgramYear() {
        UUID instId = UUID.randomUUID();
        Institution inst = Institution.builder().id(instId).aictePermanentId("1-101").name("COEP").build();
        when(institutionRepository.findById(instId)).thenReturn(Optional.of(inst));

        ProgramRequest.QuotaAllocationDto general = new ProgramRequest.QuotaAllocationDto();
        general.setQuotaType(QuotaType.GENERAL);
        general.setSanctionedSeats(54);
        ProgramRequest.QuotaAllocationDto ews = new ProgramRequest.QuotaAllocationDto();
        ews.setQuotaType(QuotaType.EWS);
        ews.setSanctionedSeats(6);

        ProgramRequest req = new ProgramRequest();
        req.setProgramCode("btech-cse");
        req.setProgramName("B.Tech Computer Science");
        req.setLevel(ProgramLevel.UG);
        req.setAcademicYear("2026-27");
        req.setApprovedIntake(60);
        req.setQuotas(List.of(general, ews));

        when(programRepository.findByInstitutionIdAndProgramCodeAndAcademicYear(instId, "BTECH-CSE", "2026-27"))
                .thenReturn(Optional.empty());
        when(programRepository.save(any(Program.class))).thenAnswer(inv -> {
            Program p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        when(programQuotaRepository.findByProgramIdAndQuotaType(any(), any())).thenReturn(Optional.empty());
        when(programQuotaRepository.save(any(ProgramQuota.class))).thenAnswer(inv -> inv.getArgument(0));

        ProgramResponse resp = service.createProgram(instId, req, null);
        assertEquals("BTECH-CSE", resp.getProgramCode());
        assertEquals(2, resp.getQuotas().size());

        when(programRepository.findByInstitutionIdAndProgramCodeAndAcademicYear(instId, "BTECH-CSE", "2026-27"))
                .thenReturn(Optional.of(Program.builder().id(UUID.randomUUID()).build()));
        assertThrows(ConflictException.class, () -> service.createProgram(instId, req, null));
    }

    @Test
    void rejectsCrossInstitutionQuotaUpdateAndMissingInstitution() {
        UUID instA = UUID.randomUUID();
        UUID instB = UUID.randomUUID();
        UUID progId = UUID.randomUUID();

        when(institutionRepository.findById(instA)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getInstitution(instA));

        Program programBelongingToB = Program.builder().id(progId).institutionId(instB).programCode("MBA").build();
        when(programRepository.findById(progId)).thenReturn(Optional.of(programBelongingToB));

        assertThrows(BadRequestException.class,
                () -> service.updateProgramQuotas(instA, progId, List.of(), null));
    }
}
