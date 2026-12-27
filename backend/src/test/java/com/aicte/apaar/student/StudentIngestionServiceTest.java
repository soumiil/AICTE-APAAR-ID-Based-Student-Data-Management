package com.aicte.apaar.student;

import com.aicte.apaar.apaar.service.MockApaarVerificationService;
import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.entity.User;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.UnauthorizedException;
import com.aicte.apaar.institution.entity.*;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.student.dto.ErpBatchRequest;
import com.aicte.apaar.student.dto.StudentIngestionRequest;
import com.aicte.apaar.student.dto.StudentRecordResponse;
import com.aicte.apaar.student.entity.*;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.student.repository.UploadBatchErrorRepository;
import com.aicte.apaar.student.repository.UploadBatchJobRepository;
import com.aicte.apaar.student.service.StudentIngestionService;
import com.aicte.apaar.validation.service.BatchErrorReportService;
import com.aicte.apaar.validation.service.ValidationEngine;
import com.aicte.apaar.verification.service.CredentialService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudentIngestionServiceTest {

    @Mock private StudentRecordRepository studentRecordRepository;
    @Mock private UploadBatchJobRepository uploadBatchJobRepository;
    @Mock private UploadBatchErrorRepository uploadBatchErrorRepository;
    @Mock private InstitutionRepository institutionRepository;
    @Mock private ProgramRepository programRepository;
    @Mock private ProgramQuotaRepository programQuotaRepository;
    @Mock private CredentialService credentialService;

    private AuditLogService auditLogService;
    private BlindIndexService blindIndexService;
    private StudentIngestionService ingestionService;
    private BatchErrorReportService errorReportService;

    private UUID instId;
    private UUID programId;
    private Institution institution;
    private Program program;
    private UserPrincipal collegeAdmin;
    private UserPrincipal studentUser;
    private String aaravApaar;
    private String priyaApaar;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(null, null) {
            @Override
            public AuditLog record(UUID actorId, String actorEmail, String actorRole, UUID institutionId,
                                   String actionType, String entityType, String entityId, String payloadSummary) {
                return null;
            }
        };
        MockApaarVerificationService apaarService = new MockApaarVerificationService();
        apaarService.initDefaultRegistry();
        blindIndexService = new BlindIndexService();
        ValidationEngine validationEngine = new ValidationEngine(
                apaarService, programRepository, programQuotaRepository, studentRecordRepository, blindIndexService);

        ingestionService = new StudentIngestionService(
                studentRecordRepository, uploadBatchJobRepository, uploadBatchErrorRepository,
                institutionRepository, programRepository, programQuotaRepository,
                validationEngine, blindIndexService, credentialService, auditLogService);
        errorReportService = new BatchErrorReportService();

        instId = UUID.randomUUID();
        programId = UUID.randomUUID();
        institution = Institution.builder().id(instId).aictePermanentId("1-101").name("COEP Tech").build();
        program = Program.builder()
                .id(programId).institutionId(instId)
                .programCode("BTECH-CSE").programName("B.Tech CSE")
                .level(ProgramLevel.UG).academicYear("2026-27").approvedIntake(60).build();

        collegeAdmin = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("nodal@coep.edu").passwordHash("x")
                .role(Role.COLLEGE_ADMINISTRATION).institutionId(instId).active(true).build());
        studentUser = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("aarav@student.edu").passwordHash("x")
                .role(Role.STUDENT).active(true).build());

        aaravApaar = MockApaarVerificationService.generateValidApaarId("10000000001");
        priyaApaar = MockApaarVerificationService.generateValidApaarId("10000000002");

        lenient().when(institutionRepository.findById(instId)).thenReturn(Optional.of(institution));
        lenient().when(programRepository.findById(programId)).thenReturn(Optional.of(program));
        lenient().when(programRepository.findByInstitutionIdAndProgramCodeAndAcademicYear(instId, "BTECH-CSE", "2026-27"))
                .thenReturn(Optional.of(program));
        lenient().when(studentRecordRepository.save(any(StudentRecord.class))).thenAnswer(inv -> {
            StudentRecord r = inv.getArgument(0);
            if (r.getId() == null) r.setId(UUID.randomUUID());
            return r;
        });
    }

    private StudentIngestionRequest validRequest(String apaar, String fullName, LocalDate dob, String gender) {
        return StudentIngestionRequest.builder()
                .institutionId(instId)
                .programId(programId)
                .programCode("BTECH-CSE")
                .academicYear("2026-27")
                .quotaType(QuotaType.GENERAL)
                .rollNumber("26COEP001")
                .apaarId(apaar)
                .fullName(fullName)
                .dateOfBirth(dob)
                .gender(gender)
                .domicileState("Maharashtra")
                .nationality("INDIAN")
                .build();
    }

    @Test
    void submitSelfServiceQueuesPendingAndManualIngestVerifiesOrQuarantines() {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(0).build()));
        when(studentRecordRepository.findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());
        when(studentRecordRepository.findByInstitutionIdAndProgramIdAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());

        StudentIngestionRequest req = validRequest(aaravApaar, "Aarav Sharma", LocalDate.of(2005, 4, 15), "MALE");
        StudentRecordResponse selfService = ingestionService.submitSelfService(req, studentUser);
        assertEquals(EnrollmentStatus.PENDING_INSTITUTION_APPROVAL, selfService.getEnrollmentStatus());
        assertEquals(IngestionSource.STUDENT_SELF_SERVICE, selfService.getIngestionSource());
        assertEquals("XXXXXXXX" + aaravApaar.substring(8), selfService.getApaarIdMasked());

        // Manual ingest succeeds when atomic seat increment returns 1
        when(programQuotaRepository.incrementFilledSeatsIfAvailable(programId, QuotaType.GENERAL)).thenReturn(1);
        StudentRecordResponse manualVerified = ingestionService.ingestManual(req, collegeAdmin);
        assertEquals(EnrollmentStatus.VERIFIED, manualVerified.getEnrollmentStatus());
        assertNotNull(manualVerified.getVerifiedAt());

        // Concurrent seat cap reached -> quarantined
        when(programQuotaRepository.incrementFilledSeatsIfAvailable(programId, QuotaType.GENERAL)).thenReturn(0);
        StudentRecordResponse quarantined = ingestionService.ingestManual(req, collegeAdmin);
        assertEquals(EnrollmentStatus.QUARANTINED, quarantined.getEnrollmentStatus());
        assertTrue(quarantined.getViolations().stream()
                .anyMatch(v -> "RULE_3_QUOTA_CAP_EXCEEDED".equals(v.getRuleCode())));
    }

    @Test
    void approvalRejectionAndLifecycleTransitionsManageQuotaSeatsAndTenantBounds() {
        UUID recordId = UUID.randomUUID();
        StudentRecord pending = StudentRecord.builder()
                .id(recordId).institutionId(instId).programId(programId).academicYear("2026-27")
                .quotaType(QuotaType.GENERAL).apaarId(aaravApaar).fullName("Aarav Sharma")
                .dateOfBirth(LocalDate.of(2005, 4, 15)).gender("MALE").domicileState("Maharashtra")
                .nationality("INDIAN").enrollmentStatus(EnrollmentStatus.PENDING_INSTITUTION_APPROVAL)
                .build();

        when(studentRecordRepository.findById(recordId)).thenReturn(Optional.of(pending));
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(0).build()));
        when(studentRecordRepository.findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());
        when(studentRecordRepository.findByInstitutionIdAndProgramIdAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());
        when(programQuotaRepository.incrementFilledSeatsIfAvailable(programId, QuotaType.GENERAL)).thenReturn(1);

        StudentRecordResponse approved = ingestionService.approveStudent(recordId, collegeAdmin);
        assertEquals(EnrollmentStatus.VERIFIED, approved.getEnrollmentStatus());

        // Cross-institution college admin blocked
        UserPrincipal otherCollegeAdmin = new UserPrincipal(User.builder()
                .id(UUID.randomUUID()).email("other@rvce.edu").passwordHash("x")
                .role(Role.COLLEGE_ADMINISTRATION).institutionId(UUID.randomUUID()).active(true).build());
        assertThrows(UnauthorizedException.class, () -> ingestionService.approveStudent(recordId, otherCollegeAdmin));

        // Lifecycle transition releases quota seat
        assertThrows(BadRequestException.class,
                () -> ingestionService.updateLifecycleStatus(recordId, EnrollmentStatus.VERIFIED, collegeAdmin));
        StudentRecordResponse transferred = ingestionService.updateLifecycleStatus(
                recordId, EnrollmentStatus.TRANSFERRED, collegeAdmin);
        assertEquals(EnrollmentStatus.TRANSFERRED, transferred.getEnrollmentStatus());
        verify(programQuotaRepository, times(1)).decrementFilledSeats(programId, QuotaType.GENERAL);

        // Rejecting a VERIFIED student also decrements filled seats
        pending.setEnrollmentStatus(EnrollmentStatus.VERIFIED);
        StudentRecordResponse rejected = ingestionService.rejectStudent(recordId, "Document mismatch", collegeAdmin);
        assertEquals(EnrollmentStatus.REJECTED, rejected.getEnrollmentStatus());
        verify(programQuotaRepository, times(2)).decrementFilledSeats(programId, QuotaType.GENERAL);
    }

    @Test
    void bulkCsvAndXlsxUploadsAndErrorReportsProcessValidAndInvalidRows() throws Exception {
        when(programQuotaRepository.findByProgramIdAndQuotaType(programId, QuotaType.GENERAL))
                .thenReturn(Optional.of(ProgramQuota.builder()
                        .programId(programId).quotaType(QuotaType.GENERAL).sanctionedSeats(60).filledSeats(0).build()));
        when(programQuotaRepository.incrementFilledSeatsIfAvailable(programId, QuotaType.GENERAL)).thenReturn(1);
        when(studentRecordRepository.findByApaarIdBlindIndexAndAcademicYearAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());
        when(studentRecordRepository.findByInstitutionIdAndProgramIdAndEnrollmentStatusIn(any(), any(), any()))
                .thenReturn(List.of());
        when(uploadBatchJobRepository.save(any(UploadBatchJob.class))).thenAnswer(inv -> {
            UploadBatchJob b = inv.getArgument(0);
            if (b.getId() == null) b.setId(UUID.randomUUID());
            return b;
        });

        List<UploadBatchError> capturedErrors = new ArrayList<>();
        when(uploadBatchErrorRepository.saveAll(any())).thenAnswer(inv -> {
            List<UploadBatchError> list = inv.getArgument(0);
            capturedErrors.addAll(list);
            return list;
        });

        String csv = "programCode,academicYear,quotaType,rollNumber,apaarId,fullName,dateOfBirth,gender,email,phone,address,domicileState,nationality\n"
                + "BTECH-CSE,2026-27,GENERAL,26CSE01," + aaravApaar + ",Aarav Sharma,2005-04-15,MALE,a@edu.in,9876543210,Pune,Maharashtra,INDIAN\n"
                + "BTECH-CSE,2026-27,GENERAL,26CSE02,100000000019,Bad Checksum,2005-04-15,MALE,b@edu.in,9876543211,Pune,Maharashtra,INDIAN\n";

        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "intake.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        UploadBatchJob csvJob = ingestionService.processBulkUpload(instId, csvFile, collegeAdmin);

        assertEquals("CSV", csvJob.getSourceType());
        assertEquals(2, csvJob.getTotalRows());
        assertEquals(1, csvJob.getValidRows());
        assertEquals(1, csvJob.getInvalidRows());
        assertEquals("COMPLETED_WITH_ERRORS", csvJob.getStatus());
        assertFalse(capturedErrors.isEmpty());

        // Verify error report CSV & XLSX + templates
        byte[] errCsv = errorReportService.generateErrorReportCsv(capturedErrors);
        byte[] errXlsx = errorReportService.generateErrorReportXlsx(capturedErrors);
        byte[] tplCsv = errorReportService.generateTemplateCsv();
        byte[] tplXlsx = errorReportService.generateTemplateXlsx();
        assertTrue(new String(errCsv, StandardCharsets.UTF_8).contains("RULE_1_APAAR_AUTHENTICITY"));
        assertTrue(errXlsx.length > 0);
        assertTrue(new String(tplCsv, StandardCharsets.UTF_8).contains("programCode,academicYear"));
        assertTrue(tplXlsx.length > 0);

        // Now test real XLSX bulk upload parsing
        byte[] xlsxBytes;
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Students");
            Row header = sheet.createRow(0);
            String[] cols = {"programCode", "academicYear", "quotaType", "rollNumber", "apaarId",
                    "fullName", "dateOfBirth", "gender", "domicileState", "nationality"};
            for (int i = 0; i < cols.length; i++) header.createCell(i).setCellValue(cols[i]);

            Row r1 = sheet.createRow(1);
            String[] vals = {"BTECH-CSE", "2026-27", "GENERAL", "26CSE03", priyaApaar,
                    "Priya Nair", "2005-08-22", "FEMALE", "Karnataka", "INDIAN"};
            for (int i = 0; i < vals.length; i++) r1.createCell(i).setCellValue(vals[i]);
            wb.write(out);
            xlsxBytes = out.toByteArray();
        }

        MockMultipartFile xlsxFile = new MockMultipartFile(
                "file", "intake.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsxBytes);
        UploadBatchJob xlsxJob = ingestionService.processBulkUpload(instId, xlsxFile, collegeAdmin);
        assertEquals("XLSX", xlsxJob.getSourceType());
        assertEquals(1, xlsxJob.getTotalRows());
        assertEquals(1, xlsxJob.getValidRows());
        assertEquals("COMPLETED", xlsxJob.getStatus());
    }

    @Test
    void erpBatchHonorsIdempotencyKeyWithoutReprocessing() {
        UploadBatchJob existing = UploadBatchJob.builder()
                .id(UUID.randomUUID())
                .institutionId(instId)
                .sourceType("ERP_WEBHOOK")
                .idempotencyKey("erp-sync-001")
                .status("COMPLETED")
                .totalRows(3)
                .validRows(3)
                .build();

        when(uploadBatchJobRepository.findByIdempotencyKey("erp-sync-001")).thenReturn(Optional.of(existing));

        ErpBatchRequest req = new ErpBatchRequest();
        req.setInstitutionId(instId);
        req.setStudents(List.of(validRequest(aaravApaar, "Aarav Sharma", LocalDate.of(2005, 4, 15), "MALE")));

        UploadBatchJob result = ingestionService.processErpBatch(req, "erp-sync-001", collegeAdmin);
        assertEquals(existing.getId(), result.getId());
        verify(uploadBatchJobRepository, never()).save(any());
    }
}
