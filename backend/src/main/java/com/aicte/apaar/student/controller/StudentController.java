package com.aicte.apaar.student.controller;

import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.dto.ApiResponse;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.student.dto.StudentIngestionRequest;
import com.aicte.apaar.student.dto.StudentRecordResponse;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.UploadBatchError;
import com.aicte.apaar.student.entity.UploadBatchJob;
import com.aicte.apaar.student.service.StudentIngestionService;
import com.aicte.apaar.validation.service.BatchErrorReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/students")
@RequiredArgsConstructor
@Tag(name = "Student Ingestion & Validation", description = "Self-service submission, manual entry, bulk CSV/XLSX ingestion, approval queue, and error reports")
public class StudentController {

    private final StudentIngestionService studentIngestionService;
    private final BatchErrorReportService batchErrorReportService;

    @PostMapping("/self-service")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Student self-service APAAR enrollment submission (queued as PENDING_INSTITUTION_APPROVAL)")
    public ApiResponse<StudentRecordResponse> submitSelfService(
            @Valid @RequestBody StudentIngestionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Submission queued for institution approval",
                studentIngestionService.submitSelfService(request, principal));
    }

    @GetMapping("/my-submissions")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "List enrollment submissions linked to the authenticated student")
    public ApiResponse<List<StudentRecordResponse>> mySubmissions(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(studentIngestionService.listMySubmissions(principal));
    }

    @PostMapping("/manual")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Manual single-student ingestion with synchronous 6-rule ValidationEngine checks")
    public ApiResponse<StudentRecordResponse> ingestManual(
            @Valid @RequestBody StudentIngestionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID institutionId = resolveTenantInstitution(principal, request.getInstitutionId());
        request.setInstitutionId(institutionId);
        return ApiResponse.ok(studentIngestionService.ingestManual(request, principal));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "List student records for an institution (filterable by enrollmentStatus)")
    public ApiResponse<List<StudentRecordResponse>> listStudents(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) UUID institutionId,
            @RequestParam(required = false) EnrollmentStatus status
    ) {
        UUID targetInst = resolveTenantInstitution(principal, institutionId);
        return ApiResponse.ok(studentIngestionService.listStudentsForInstitution(targetInst, status));
    }

    @PostMapping("/{studentId}/approve")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Approve a pending/quarantined student submission via 6-rule ValidationEngine")
    public ApiResponse<StudentRecordResponse> approveStudent(
            @PathVariable UUID studentId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(studentIngestionService.approveStudent(studentId, principal));
    }

    @PostMapping("/{studentId}/reject")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Reject a student submission")
    public ApiResponse<StudentRecordResponse> rejectStudent(
            @PathVariable UUID studentId,
            @RequestParam(required = false) String reason,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        if (reason != null && reason.trim().length() > 500) {
            throw new BadRequestException("Rejection reason must not exceed 500 characters");
        }
        return ApiResponse.ok(studentIngestionService.rejectStudent(studentId, reason != null ? reason.trim() : null, principal));
    }

    @PostMapping("/{studentId}/lifecycle")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Mark verified student as TRANSFERRED or DROPPED_OUT (releases quota seat & revokes JWS credential)")
    public ApiResponse<StudentRecordResponse> updateLifecycle(
            @PathVariable UUID studentId,
            @RequestParam EnrollmentStatus targetStatus,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) UUID targetInstitutionId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        if (reason != null && reason.trim().length() > 500) {
            throw new BadRequestException("Lifecycle transition reason must not exceed 500 characters");
        }
        return ApiResponse.ok(studentIngestionService.updateLifecycleStatus(
                studentId,
                targetStatus,
                reason != null ? reason.trim() : null,
                targetInstitutionId,
                principal
        ));
    }

    @PostMapping(value = "/bulk-upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Upload bulk CSV or XLSX student dataset and execute 6-rule validation")
    public ApiResponse<UploadBatchJob> bulkUpload(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) UUID institutionId,
            @RequestParam("file") MultipartFile file
    ) {
        UUID targetInst = resolveTenantInstitution(principal, institutionId);
        return ApiResponse.ok("Batch upload processed",
                studentIngestionService.processBulkUpload(targetInst, file, principal));
    }

    @GetMapping("/batches")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "List bulk upload batch jobs for an institution")
    public ApiResponse<List<UploadBatchJob>> listBatches(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) UUID institutionId
    ) {
        UUID targetInst = resolveTenantInstitution(principal, institutionId);
        return ApiResponse.ok(studentIngestionService.listBatches(targetInst));
    }

    @GetMapping("/batches/{batchId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Get batch job summary")
    public ApiResponse<UploadBatchJob> getBatch(
            @PathVariable UUID batchId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UploadBatchJob batch = assertCanAccessBatch(batchId, principal);
        return ApiResponse.ok(batch);
    }

    @GetMapping("/batches/{batchId}/errors")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Get row-level validation errors for a batch job")
    public ApiResponse<List<UploadBatchError>> getBatchErrors(
            @PathVariable UUID batchId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        assertCanAccessBatch(batchId, principal);
        return ApiResponse.ok(studentIngestionService.getBatchErrors(batchId));
    }

    @GetMapping("/batches/{batchId}/errors/export")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Download row-level validation error report as CSV or XLSX")
    public ResponseEntity<byte[]> exportBatchErrors(
            @PathVariable UUID batchId,
            @RequestParam(defaultValue = "csv") String format,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        assertCanAccessBatch(batchId, principal);
        String normalizedFormat = normalizeExportFormat(format);
        List<UploadBatchError> errors = studentIngestionService.getBatchErrors(batchId);
        if ("xlsx".equals(normalizedFormat)) {
            byte[] bytes = batchErrorReportService.generateErrorReportXlsx(errors);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=batch-" + batchId + "-errors.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(bytes);
        }
        byte[] bytes = batchErrorReportService.generateErrorReportCsv(errors);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=batch-" + batchId + "-errors.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(bytes);
    }

    @GetMapping("/template")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Download standardized student upload template (CSV or XLSX)")
    public ResponseEntity<byte[]> downloadTemplate(@RequestParam(defaultValue = "csv") String format) {
        String normalizedFormat = normalizeExportFormat(format);
        if ("xlsx".equals(normalizedFormat)) {
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=aicte-student-template.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(batchErrorReportService.generateTemplateXlsx());
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=aicte-student-template.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(batchErrorReportService.generateTemplateCsv());
    }

    private UploadBatchJob assertCanAccessBatch(UUID batchId, UserPrincipal principal) {
        UploadBatchJob batch = studentIngestionService.getBatch(batchId);
        if (principal.getRole() == Role.COLLEGE_ADMINISTRATION
                && (principal.getInstitutionId() == null || !principal.getInstitutionId().equals(batch.getInstitutionId()))) {
            throw new AccessDeniedException("You do not have access to batch " + batchId);
        }
        return batch;
    }

    private String normalizeExportFormat(String format) {
        String normalized = format != null ? format.trim().toLowerCase() : "csv";
        if (!"csv".equals(normalized) && !"xlsx".equals(normalized)) {
            throw new BadRequestException("Unsupported export format: " + format + ". Allowed values are csv, xlsx.");
        }
        return normalized;
    }

    private UUID resolveTenantInstitution(UserPrincipal principal, UUID requestedInstitutionId) {
        if (principal.getRole() == Role.COLLEGE_ADMINISTRATION) {
            if (principal.getInstitutionId() == null) {
                throw new BadRequestException("College admin account is not bound to an institutionId");
            }
            return principal.getInstitutionId();
        }
        if (requestedInstitutionId == null) {
            throw new BadRequestException("institutionId parameter is required");
        }
        return requestedInstitutionId;
    }
}
