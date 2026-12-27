package com.aicte.apaar.student.service;

import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.crypto.BlindIndexService;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.common.exception.UnauthorizedException;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.entity.QuotaType;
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
import com.aicte.apaar.validation.dto.StudentValidationCandidate;
import com.aicte.apaar.validation.dto.ValidationResult;
import com.aicte.apaar.validation.dto.ValidationViolation;
import com.aicte.apaar.validation.service.ValidationEngine;
import com.aicte.apaar.verification.service.CredentialService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class StudentIngestionService {

    private final StudentRecordRepository studentRecordRepository;
    private final UploadBatchJobRepository uploadBatchJobRepository;
    private final UploadBatchErrorRepository uploadBatchErrorRepository;
    private final InstitutionRepository institutionRepository;
    private final ProgramRepository programRepository;
    private final ProgramQuotaRepository programQuotaRepository;
    private final ValidationEngine validationEngine;
    private final BlindIndexService blindIndexService;
    private final CredentialService credentialService;
    private final AuditLogService auditLogService;

    @Transactional
    public StudentRecordResponse submitSelfService(StudentIngestionRequest request, UserPrincipal actor) {
        Program program = resolveProgram(request.getInstitutionId(), request.getProgramId(),
                request.getProgramCode(), request.getAcademicYear());

        StudentValidationCandidate candidate = toCandidate(null, request, program.getId());
        ValidationResult preview = validationEngine.validate(candidate, false);

        StudentRecord record = buildStudentEntity(
                request,
                program.getId(),
                EnrollmentStatus.PENDING_INSTITUTION_APPROVAL,
                IngestionSource.STUDENT_SELF_SERVICE,
                actor != null ? actor.getId() : null,
                null,
                null,
                preview.getSummary()
        );
        StudentRecord saved = studentRecordRepository.save(record);

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "STUDENT",
                actor != null ? actor.getRole().name() : "STUDENT",
                saved.getInstitutionId(),
                "STUDENT_SELF_SERVICE_SUBMITTED",
                "STUDENT_RECORD",
                saved.getId().toString(),
                "Student self-service submission queued for institution approval"
        );

        return toResponse(saved, preview.getViolations());
    }

    @Transactional
    public StudentRecordResponse ingestManual(StudentIngestionRequest request, UserPrincipal actor) {
        Program program = resolveProgram(request.getInstitutionId(), request.getProgramId(),
                request.getProgramCode(), request.getAcademicYear());

        StudentValidationCandidate candidate = toCandidate(null, request, program.getId());
        ValidationResult result = validationEngine.validate(candidate, true);

        EnrollmentStatus status = EnrollmentStatus.QUARANTINED;
        Instant verifiedAt = null;
        if (result.isValid()) {
            int incremented = programQuotaRepository.incrementFilledSeatsIfAvailable(
                    program.getId(), request.getQuotaType()
            );
            if (incremented == 1) {
                status = EnrollmentStatus.VERIFIED;
                verifiedAt = Instant.now();
            } else {
                result = ValidationResult.builder()
                        .valid(false)
                        .hasWarnings(false)
                        .violations(List.of(ValidationViolation.builder()
                                .ruleCode("RULE_3_QUOTA_CAP_EXCEEDED")
                                .severity("ERROR")
                                .fieldName("quotaType")
                                .message("Concurrent seat capacity reached for quota " + request.getQuotaType())
                                .suggestedFix("Choose another quota or increase sanctioned intake.")
                                .build()))
                        .summary("RULE_3_QUOTA_CAP_EXCEEDED")
                        .build();
            }
        }

        StudentRecord entity = buildStudentEntity(
                request,
                program.getId(),
                status,
                IngestionSource.COLLEGE_MANUAL,
                actor != null ? actor.getId() : null,
                status == EnrollmentStatus.VERIFIED && actor != null ? actor.getId() : null,
                null,
                result.getSummary()
        );
        entity.setVerifiedAt(verifiedAt);
        StudentRecord saved = studentRecordRepository.save(entity);

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "SYSTEM",
                actor != null ? actor.getRole().name() : "SYSTEM",
                saved.getInstitutionId(),
                status == EnrollmentStatus.VERIFIED ? "STUDENT_MANUAL_VERIFIED" : "STUDENT_MANUAL_QUARANTINED",
                "STUDENT_RECORD",
                saved.getId().toString(),
                "Manual ingestion status=" + status + " | " + result.getSummary()
        );

        return toResponse(saved, result.getViolations());
    }

    @Transactional
    public StudentRecordResponse approveStudent(UUID studentId, UserPrincipal actor) {
        StudentRecord existing = getAuthorizedRecord(studentId, actor);
        if (existing.getEnrollmentStatus() == EnrollmentStatus.VERIFIED) {
            return toResponse(existing, List.of());
        }
        if (existing.getEnrollmentStatus() != EnrollmentStatus.PENDING_INSTITUTION_APPROVAL
                && existing.getEnrollmentStatus() != EnrollmentStatus.QUARANTINED) {
            throw new BadRequestException(
                    "Cannot approve student record in status " + existing.getEnrollmentStatus());
        }

        StudentValidationCandidate candidate = StudentValidationCandidate.builder()
                .existingStudentId(existing.getId())
                .institutionId(existing.getInstitutionId())
                .programId(existing.getProgramId())
                .academicYear(existing.getAcademicYear())
                .quotaType(existing.getQuotaType())
                .apaarId(existing.getApaarId())
                .fullName(existing.getFullName())
                .dateOfBirth(existing.getDateOfBirth())
                .gender(existing.getGender())
                .domicileState(existing.getDomicileState())
                .nationality(existing.getNationality())
                .rollNumber(existing.getRollNumber())
                .build();

        ValidationResult result = validationEngine.validate(candidate, true);
        if (result.isValid()) {
            int updated = programQuotaRepository.incrementFilledSeatsIfAvailable(
                    existing.getProgramId(), existing.getQuotaType()
            );
            if (updated == 1) {
                existing.setEnrollmentStatus(EnrollmentStatus.VERIFIED);
                existing.setApprovedByUserId(actor != null ? actor.getId() : null);
                existing.setVerifiedAt(Instant.now());
                existing.setValidationSummary(result.getSummary());
                StudentRecord saved = studentRecordRepository.save(existing);

                auditLogService.record(
                        actor != null ? actor.getId() : null,
                        actor != null ? actor.getEmail() : "SYSTEM",
                        actor != null ? actor.getRole().name() : "SYSTEM",
                        saved.getInstitutionId(),
                        "STUDENT_APPROVED",
                        "STUDENT_RECORD",
                        saved.getId().toString(),
                        "Approved student submission; all 6 validation rules passed"
                );
                return toResponse(saved, List.of());
            }
        }

        existing.setEnrollmentStatus(EnrollmentStatus.QUARANTINED);
        existing.setValidationSummary(result.getSummary());
        StudentRecord saved = studentRecordRepository.save(existing);

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "SYSTEM",
                actor != null ? actor.getRole().name() : "SYSTEM",
                saved.getInstitutionId(),
                "STUDENT_APPROVAL_QUARANTINED",
                "STUDENT_RECORD",
                saved.getId().toString(),
                "Quarantined during approval: " + result.getSummary()
        );
        return toResponse(saved, result.getViolations());
    }

    @Transactional
    public StudentRecordResponse rejectStudent(UUID studentId, String reason, UserPrincipal actor) {
        StudentRecord existing = getAuthorizedRecord(studentId, actor);
        if (existing.getEnrollmentStatus() == EnrollmentStatus.TRANSFERRED
                || existing.getEnrollmentStatus() == EnrollmentStatus.DROPPED_OUT) {
            throw new BadRequestException(
                    "Cannot reject student record already marked as " + existing.getEnrollmentStatus());
        }
        boolean wasVerified = existing.getEnrollmentStatus() == EnrollmentStatus.VERIFIED;
        if (wasVerified) {
            programQuotaRepository.decrementFilledSeats(existing.getProgramId(), existing.getQuotaType());
        }
        existing.setEnrollmentStatus(EnrollmentStatus.REJECTED);
        existing.setValidationSummary(reason != null && !reason.isBlank() ? reason : "Rejected by Institution Administration");
        StudentRecord saved = studentRecordRepository.save(existing);

        if (wasVerified) {
            credentialService.revokeCredentialsForStudentRecord(
                    saved.getId(), "Enrollment rejected: " + saved.getValidationSummary(), actor);
        }

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "SYSTEM",
                actor != null ? actor.getRole().name() : "SYSTEM",
                saved.getInstitutionId(),
                "STUDENT_REJECTED",
                "STUDENT_RECORD",
                saved.getId().toString(),
                "Rejected student submission: " + saved.getValidationSummary()
        );
        return toResponse(saved, List.of());
    }

    @Transactional
    public StudentRecordResponse updateLifecycleStatus(
            UUID studentId,
            EnrollmentStatus targetStatus,
            UserPrincipal actor
    ) {
        return updateLifecycleStatus(studentId, targetStatus, null, null, actor);
    }

    @Transactional
    public StudentRecordResponse updateLifecycleStatus(
            UUID studentId,
            EnrollmentStatus targetStatus,
            String reason,
            UUID targetInstitutionId,
            UserPrincipal actor
    ) {
        if (targetStatus != EnrollmentStatus.TRANSFERRED && targetStatus != EnrollmentStatus.DROPPED_OUT) {
            throw new BadRequestException("Only TRANSFERRED or DROPPED_OUT lifecycle transitions are supported here");
        }
        StudentRecord existing = getAuthorizedRecord(studentId, actor);
        if (existing.getEnrollmentStatus() != EnrollmentStatus.VERIFIED) {
            throw new BadRequestException(
                    "Only VERIFIED student records can transition to " + targetStatus
                            + " (current status: " + existing.getEnrollmentStatus() + ")");
        }

        String targetInstitutionNote = "";
        if (targetInstitutionId != null) {
            if (targetStatus != EnrollmentStatus.TRANSFERRED) {
                throw new BadRequestException("targetInstitutionId is only valid for TRANSFERRED status");
            }
            if (targetInstitutionId.equals(existing.getInstitutionId())) {
                throw new BadRequestException("Target transfer institution must differ from current institution");
            }
            Institution targetInst = institutionRepository.findById(targetInstitutionId)
                    .orElseThrow(() -> new ResourceNotFoundException("Target institution not found: " + targetInstitutionId));
            targetInstitutionNote = " to " + targetInst.getName() + " (" + targetInst.getId() + ")";
        }

        programQuotaRepository.decrementFilledSeats(existing.getProgramId(), existing.getQuotaType());
        existing.setEnrollmentStatus(targetStatus);

        String cleanReason = (reason != null && !reason.isBlank()) ? reason.trim() : null;
        String summary = "Lifecycle transitioned to " + targetStatus + targetInstitutionNote
                + (cleanReason != null ? " | Reason: " + cleanReason : "");
        existing.setValidationSummary(summary);
        StudentRecord saved = studentRecordRepository.save(existing);

        credentialService.revokeCredentialsForStudentRecord(saved.getId(), summary, actor);

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "SYSTEM",
                actor != null ? actor.getRole().name() : "SYSTEM",
                saved.getInstitutionId(),
                "STUDENT_STATUS_" + targetStatus.name(),
                "STUDENT_RECORD",
                saved.getId().toString(),
                summary
        );
        return toResponse(saved, List.of());
    }

    @Transactional
    public UploadBatchJob processBulkUpload(UUID institutionId, MultipartFile file, UserPrincipal actor) {
        institutionRepository.findById(institutionId)
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found: " + institutionId));

        String originalName = file.getOriginalFilename() == null ? "upload.csv" : file.getOriginalFilename();
        String lower = originalName.toLowerCase(Locale.ROOT);
        String sourceType = lower.endsWith(".xlsx") || lower.endsWith(".xls") ? "XLSX" : "CSV";

        List<ParsedRow> rows = "XLSX".equals(sourceType) ? parseXlsx(file) : parseCsv(file);

        UploadBatchJob batch = uploadBatchJobRepository.save(UploadBatchJob.builder()
                .institutionId(institutionId)
                .uploadedByUserId(actor != null ? actor.getId() : null)
                .fileName(originalName)
                .sourceType(sourceType)
                .status("PROCESSING")
                .totalRows(rows.size())
                .startedAt(Instant.now())
                .build());

        return executeBatchValidation(batch, rows, IngestionSource.COLLEGE_BULK_UPLOAD, actor);
    }

    @Transactional
    public UploadBatchJob processErpBatch(
            ErpBatchRequest request,
            String idempotencyKey,
            UserPrincipal actor
    ) {
        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            Optional<UploadBatchJob> existing = uploadBatchJobRepository.findByIdempotencyKey(idempotencyKey.trim());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        institutionRepository.findById(request.getInstitutionId())
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found: " + request.getInstitutionId()));

        List<ParsedRow> rows = new ArrayList<>();
        int rowNum = 1;
        for (StudentIngestionRequest item : request.getStudents()) {
            rows.add(new ParsedRow(rowNum++, item.getProgramId(), item.getProgramCode(), item.getAcademicYear(),
                    item.getQuotaType() != null ? item.getQuotaType().name() : null,
                    item.getRollNumber(), item.getApaarId(), item.getFullName(),
                    item.getDateOfBirth() != null ? item.getDateOfBirth().toString() : null,
                    item.getGender(), item.getEmail(), item.getPhone(), item.getAddress(),
                    item.getDomicileState(), item.getNationality()));
        }

        UploadBatchJob batch = uploadBatchJobRepository.save(UploadBatchJob.builder()
                .institutionId(request.getInstitutionId())
                .uploadedByUserId(actor != null ? actor.getId() : null)
                .fileName("ERP_WEBHOOK_BATCH_" + Instant.now().toEpochMilli())
                .sourceType("ERP_WEBHOOK")
                .idempotencyKey(idempotencyKey != null && !idempotencyKey.isBlank() ? idempotencyKey.trim() : null)
                .status("PROCESSING")
                .totalRows(rows.size())
                .startedAt(Instant.now())
                .build());

        return executeBatchValidation(batch, rows, IngestionSource.ERP_WEBHOOK, actor);
    }

    private UploadBatchJob executeBatchValidation(
            UploadBatchJob batch,
            List<ParsedRow> rows,
            IngestionSource ingestionSource,
            UserPrincipal actor
    ) {
        int validCount = 0;
        int invalidCount = 0;
        int warningCount = 0;
        List<UploadBatchError> batchErrors = new ArrayList<>();

        for (ParsedRow row : rows) {
            try {
                QuotaType quotaType = QuotaType.valueOf(row.quotaType.trim().toUpperCase(Locale.ROOT));
                LocalDate dob = LocalDate.parse(row.dateOfBirth.trim());
                Program program = resolveProgram(batch.getInstitutionId(), row.programId, row.programCode, row.academicYear);

                StudentIngestionRequest req = StudentIngestionRequest.builder()
                        .institutionId(batch.getInstitutionId())
                        .programId(program.getId())
                        .programCode(program.getProgramCode())
                        .academicYear(row.academicYear.trim())
                        .quotaType(quotaType)
                        .rollNumber(row.rollNumber)
                        .apaarId(row.apaarId)
                        .fullName(row.fullName)
                        .dateOfBirth(dob)
                        .gender(row.gender)
                        .email(row.email)
                        .phone(row.phone)
                        .address(row.address)
                        .domicileState(row.domicileState)
                        .nationality(row.nationality == null || row.nationality.isBlank() ? "INDIAN" : row.nationality)
                        .build();

                StudentValidationCandidate candidate = toCandidate(null, req, program.getId());
                ValidationResult res = validationEngine.validate(candidate, true);

                if (res.isValid() && programQuotaRepository.incrementFilledSeatsIfAvailable(program.getId(), quotaType) == 1) {
                    StudentRecord saved = buildStudentEntity(
                            req,
                            program.getId(),
                            EnrollmentStatus.VERIFIED,
                            ingestionSource,
                            actor != null ? actor.getId() : null,
                            actor != null ? actor.getId() : null,
                            batch.getId(),
                            res.getSummary()
                    );
                    saved.setVerifiedAt(Instant.now());
                    studentRecordRepository.save(saved);
                    validCount++;
                    if (res.isHasWarnings()) {
                        warningCount++;
                    }
                } else {
                    invalidCount++;
                    List<ValidationViolation> vList = res.getViolations().isEmpty()
                            ? List.of(ValidationViolation.builder()
                                .ruleCode("RULE_3_QUOTA_CAP_EXCEEDED")
                                .severity("ERROR")
                                .fieldName("quotaType")
                                .message("Quota seat cap reached during batch allocation")
                                .suggestedFix("Verify sanctioned quota seats.")
                                .build())
                            : res.getViolations();

                    for (ValidationViolation v : vList) {
                        batchErrors.add(UploadBatchError.builder()
                                .batchJobId(batch.getId())
                                .rowNumber(row.rowNumber)
                                .apaarIdMasked(maskApaar(row.apaarId))
                                .studentName(row.fullName)
                                .ruleCode(v.getRuleCode())
                                .severity(v.getSeverity())
                                .fieldName(v.getFieldName())
                                .errorMessage(v.getMessage())
                                .suggestedFix(v.getSuggestedFix())
                                .build());
                    }
                }
            } catch (Exception ex) {
                invalidCount++;
                batchErrors.add(UploadBatchError.builder()
                        .batchJobId(batch.getId())
                        .rowNumber(row.rowNumber)
                        .apaarIdMasked(maskApaar(row.apaarId))
                        .studentName(row.fullName)
                        .ruleCode("ROW_PARSE_ERROR")
                        .severity("ERROR")
                        .fieldName("row")
                        .errorMessage(ex.getMessage())
                        .suggestedFix("Check dateOfBirth (YYYY-MM-DD), programCode, academicYear, and quotaType.")
                        .build());
            }
        }

        if (!batchErrors.isEmpty()) {
            uploadBatchErrorRepository.saveAll(batchErrors);
        }

        batch.setValidRows(validCount);
        batch.setInvalidRows(invalidCount);
        batch.setWarningRows(warningCount);
        batch.setStatus(invalidCount > 0 ? "COMPLETED_WITH_ERRORS" : "COMPLETED");
        batch.setCompletedAt(Instant.now());
        UploadBatchJob completed = uploadBatchJobRepository.save(batch);

        auditLogService.record(
                actor != null ? actor.getId() : null,
                actor != null ? actor.getEmail() : "ERP_SYSTEM",
                actor != null ? actor.getRole().name() : "INTEGRATION",
                batch.getInstitutionId(),
                "BATCH_INGESTION_COMPLETED",
                "UPLOAD_BATCH",
                completed.getId().toString(),
                String.format("Source=%s total=%d valid=%d invalid=%d",
                        batch.getSourceType(), completed.getTotalRows(), validCount, invalidCount)
        );

        return completed;
    }

    @Transactional(readOnly = true)
    public List<StudentRecordResponse> listStudentsForInstitution(UUID institutionId, EnrollmentStatus status) {
        List<StudentRecord> list = status == null
                ? studentRecordRepository.findByInstitutionIdOrderByCreatedAtDesc(institutionId)
                : studentRecordRepository.findByInstitutionIdAndEnrollmentStatusOrderByCreatedAtDesc(institutionId, status);
        return list.stream().map(r -> toResponse(r, List.of())).toList();
    }

    @Transactional(readOnly = true)
    public List<StudentRecordResponse> listMySubmissions(UserPrincipal principal) {
        if (principal.getApaarId() != null && !principal.getApaarId().isBlank()) {
            String blind = blindIndexService.computeApaarIndex(principal.getApaarId());
            List<StudentRecord> byApaar = studentRecordRepository.findByApaarIdBlindIndexOrderByCreatedAtDesc(blind);
            if (!byApaar.isEmpty()) {
                return byApaar.stream().map(r -> toResponse(r, List.of())).toList();
            }
        }
        return studentRecordRepository.findBySubmittedByUserIdOrderByCreatedAtDesc(principal.getId())
                .stream()
                .map(r -> toResponse(r, List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<UploadBatchJob> listBatches(UUID institutionId) {
        return uploadBatchJobRepository.findByInstitutionIdOrderByStartedAtDesc(institutionId);
    }

    @Transactional(readOnly = true)
    public UploadBatchJob getBatch(UUID batchId) {
        return uploadBatchJobRepository.findById(batchId)
                .orElseThrow(() -> new ResourceNotFoundException("Batch job not found: " + batchId));
    }

    @Transactional(readOnly = true)
    public List<UploadBatchError> getBatchErrors(UUID batchId) {
        return uploadBatchErrorRepository.findByBatchJobIdOrderByRowNumberAsc(batchId);
    }

    private Program resolveProgram(UUID institutionId, UUID programId, String programCode, String academicYear) {
        if (programId != null) {
            Program prog = programRepository.findById(programId)
                    .orElseThrow(() -> new ResourceNotFoundException("Program not found: " + programId));
            if (!prog.getInstitutionId().equals(institutionId)) {
                throw new BadRequestException("Program does not belong to institution " + institutionId);
            }
            return prog;
        }
        if (programCode == null || programCode.isBlank() || academicYear == null || academicYear.isBlank()) {
            throw new BadRequestException("Either programId or (programCode + academicYear) is required");
        }
        return programRepository.findByInstitutionIdAndProgramCodeAndAcademicYear(
                institutionId, programCode.trim().toUpperCase(Locale.ROOT), academicYear.trim()
        ).orElseThrow(() -> new ResourceNotFoundException(
                "Program " + programCode + " (" + academicYear + ") not found for institution"));
    }

    private StudentRecord getAuthorizedRecord(UUID studentId, UserPrincipal actor) {
        StudentRecord existing = studentRecordRepository.findById(studentId)
                .orElseThrow(() -> new ResourceNotFoundException("Student record not found: " + studentId));
        if (actor != null && actor.getRole() == Role.COLLEGE_ADMINISTRATION
                && !existing.getInstitutionId().equals(actor.getInstitutionId())) {
            throw new UnauthorizedException("Cannot access student record belonging to another institution");
        }
        return existing;
    }

    private StudentValidationCandidate toCandidate(UUID existingId, StudentIngestionRequest req, UUID programId) {
        return StudentValidationCandidate.builder()
                .existingStudentId(existingId)
                .institutionId(req.getInstitutionId())
                .programId(programId)
                .academicYear(req.getAcademicYear())
                .quotaType(req.getQuotaType())
                .apaarId(req.getApaarId())
                .fullName(req.getFullName())
                .dateOfBirth(req.getDateOfBirth())
                .gender(req.getGender())
                .domicileState(req.getDomicileState())
                .nationality(req.getNationality() == null || req.getNationality().isBlank() ? "INDIAN" : req.getNationality())
                .rollNumber(req.getRollNumber())
                .build();
    }

    private StudentRecord buildStudentEntity(
            StudentIngestionRequest req,
            UUID programId,
            EnrollmentStatus status,
            IngestionSource source,
            UUID submittedBy,
            UUID approvedBy,
            UUID batchJobId,
            String summary
    ) {
        String cleanApaar = req.getApaarId().trim();
        return StudentRecord.builder()
                .institutionId(req.getInstitutionId())
                .programId(programId)
                .academicYear(req.getAcademicYear().trim())
                .quotaType(req.getQuotaType())
                .rollNumber(req.getRollNumber() != null ? req.getRollNumber().trim() : null)
                .apaarId(cleanApaar)
                .apaarIdBlindIndex(blindIndexService.computeApaarIndex(cleanApaar))
                .fullName(req.getFullName().trim())
                .normalizedName(ValidationEngine.normalizeName(req.getFullName()))
                .dateOfBirth(req.getDateOfBirth())
                .gender(req.getGender().trim().toUpperCase(Locale.ROOT))
                .email(req.getEmail())
                .emailBlindIndex(blindIndexService.computeEmailIndex(req.getEmail()))
                .phone(req.getPhone())
                .phoneBlindIndex(blindIndexService.computePhoneIndex(req.getPhone()))
                .address(req.getAddress())
                .domicileState(req.getDomicileState())
                .nationality(req.getNationality() == null || req.getNationality().isBlank()
                        ? "INDIAN" : req.getNationality().trim().toUpperCase(Locale.ROOT))
                .enrollmentStatus(status)
                .ingestionSource(source)
                .submittedByUserId(submittedBy)
                .approvedByUserId(approvedBy)
                .batchJobId(batchJobId)
                .validationSummary(summary)
                .build();
    }

    public StudentRecordResponse toResponse(StudentRecord r, List<ValidationViolation> violations) {
        String instName = institutionRepository.findById(r.getInstitutionId()).map(Institution::getName).orElse(null);
        Program prog = programRepository.findById(r.getProgramId()).orElse(null);
        return StudentRecordResponse.builder()
                .id(r.getId())
                .institutionId(r.getInstitutionId())
                .institutionName(instName)
                .programId(r.getProgramId())
                .programCode(prog != null ? prog.getProgramCode() : null)
                .programName(prog != null ? prog.getProgramName() : null)
                .academicYear(r.getAcademicYear())
                .quotaType(r.getQuotaType())
                .rollNumber(r.getRollNumber())
                .apaarIdMasked(maskApaar(r.getApaarId()))
                .fullName(r.getFullName())
                .dateOfBirth(r.getDateOfBirth())
                .gender(r.getGender())
                .email(r.getEmail())
                .phone(r.getPhone())
                .domicileState(r.getDomicileState())
                .nationality(r.getNationality())
                .enrollmentStatus(r.getEnrollmentStatus())
                .ingestionSource(r.getIngestionSource())
                .validationSummary(r.getValidationSummary())
                .violations(violations)
                .verifiedAt(r.getVerifiedAt())
                .createdAt(r.getCreatedAt())
                .build();
    }

    private List<ParsedRow> parseCsv(MultipartFile file) {
        try (InputStreamReader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setIgnoreHeaderCase(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {
            List<ParsedRow> rows = new ArrayList<>();
            int rowNum = 1;
            for (CSVRecord rec : parser) {
                rows.add(new ParsedRow(
                        rowNum++,
                        null,
                        getCsvCol(rec, "programCode"),
                        getCsvCol(rec, "academicYear"),
                        getCsvCol(rec, "quotaType"),
                        getCsvCol(rec, "rollNumber"),
                        getCsvCol(rec, "apaarId"),
                        getCsvCol(rec, "fullName"),
                        getCsvCol(rec, "dateOfBirth"),
                        getCsvCol(rec, "gender"),
                        getCsvCol(rec, "email"),
                        getCsvCol(rec, "phone"),
                        getCsvCol(rec, "address"),
                        getCsvCol(rec, "domicileState"),
                        getCsvCol(rec, "nationality")
                ));
            }
            return rows;
        } catch (IOException ex) {
            throw new BadRequestException("Unable to parse CSV upload: " + ex.getMessage());
        }
    }

    private List<ParsedRow> parseXlsx(MultipartFile file) {
        try (Workbook workbook = new XSSFWorkbook(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            Iterator<Row> iterator = sheet.iterator();
            if (!iterator.hasNext()) {
                return List.of();
            }

            Row headerRow = iterator.next();
            Map<String, Integer> colMap = new HashMap<>();
            DataFormatter formatter = new DataFormatter();
            for (Cell cell : headerRow) {
                colMap.put(formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT), cell.getColumnIndex());
            }

            List<ParsedRow> rows = new ArrayList<>();
            int rowNum = 1;
            while (iterator.hasNext()) {
                Row row = iterator.next();
                String apaar = getExcelCol(row, colMap, formatter, "apaarid");
                String name = getExcelCol(row, colMap, formatter, "fullname");
                if ((apaar == null || apaar.isBlank()) && (name == null || name.isBlank())) {
                    continue;
                }
                rows.add(new ParsedRow(
                        rowNum++,
                        null,
                        getExcelCol(row, colMap, formatter, "programcode"),
                        getExcelCol(row, colMap, formatter, "academicyear"),
                        getExcelCol(row, colMap, formatter, "quotatype"),
                        getExcelCol(row, colMap, formatter, "rollnumber"),
                        apaar,
                        name,
                        getExcelCol(row, colMap, formatter, "dateofbirth"),
                        getExcelCol(row, colMap, formatter, "gender"),
                        getExcelCol(row, colMap, formatter, "email"),
                        getExcelCol(row, colMap, formatter, "phone"),
                        getExcelCol(row, colMap, formatter, "address"),
                        getExcelCol(row, colMap, formatter, "domicilestate"),
                        getExcelCol(row, colMap, formatter, "nationality")
                ));
            }
            return rows;
        } catch (IOException ex) {
            throw new BadRequestException("Unable to parse XLSX upload: " + ex.getMessage());
        }
    }

    private String getCsvCol(CSVRecord rec, String name) {
        return rec.isMapped(name) ? rec.get(name) : "";
    }

    private String getExcelCol(Row row, Map<String, Integer> colMap, DataFormatter formatter, String key) {
        Integer idx = colMap.get(key);
        if (idx == null) {
            return "";
        }
        Cell cell = row.getCell(idx);
        return cell == null ? "" : formatter.formatCellValue(cell).trim();
    }

    private String maskApaar(String apaar) {
        if (apaar == null || apaar.length() < 4) {
            return apaar;
        }
        return "XXXXXXXX" + apaar.substring(apaar.length() - 4);
    }

    private record ParsedRow(
            int rowNumber,
            UUID programId,
            String programCode,
            String academicYear,
            String quotaType,
            String rollNumber,
            String apaarId,
            String fullName,
            String dateOfBirth,
            String gender,
            String email,
            String phone,
            String address,
            String domicileState,
            String nationality
    ) {}
}
