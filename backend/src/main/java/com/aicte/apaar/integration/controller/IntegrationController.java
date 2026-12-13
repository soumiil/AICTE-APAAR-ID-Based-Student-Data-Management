package com.aicte.apaar.integration.controller;

import com.aicte.apaar.apaar.dto.ApaarRegistryRecord;
import com.aicte.apaar.apaar.dto.ApaarVerificationResult;
import com.aicte.apaar.apaar.service.ApaarVerificationService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.dto.ApiResponse;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.integration.dto.AicteSyncResponse;
import com.aicte.apaar.integration.service.AictePortalSyncService;
import com.aicte.apaar.student.dto.ErpBatchRequest;
import com.aicte.apaar.student.entity.UploadBatchJob;
import com.aicte.apaar.student.service.StudentIngestionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/integrations")
@RequiredArgsConstructor
@Tag(name = "External Adapters & ERP Sync", description = "AICTE Portal sync, APAAR/ABC registry adapter, and ERP batch webhook")
public class IntegrationController {

    private final AictePortalSyncService aictePortalSyncService;
    private final ApaarVerificationService apaarVerificationService;
    private final StudentIngestionService studentIngestionService;

    @PostMapping("/aicte/pull")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Pull approved institutions and intakes from AICTE Portal adapter")
    public ApiResponse<AicteSyncResponse> pullFromAicte(
            @RequestParam(defaultValue = "2026-27") String academicYear,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(aictePortalSyncService.pullApprovedInstitutionsAndIntakes(academicYear, principal));
    }

    @PostMapping("/aicte/push/{institutionId}")
    @PreAuthorize("@tenantSecurity.canAccessInstitution(#institutionId)")
    @Operation(summary = "Push verified enrollment summary to AICTE Portal adapter")
    public ApiResponse<AicteSyncResponse> pushToAicte(
            @PathVariable UUID institutionId,
            @RequestParam(defaultValue = "2026-27") String academicYear,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(aictePortalSyncService.pushEnrollmentSummary(institutionId, academicYear, principal));
    }

    @GetMapping("/apaar/lookup/{apaarId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT')")
    @Operation(summary = "Lookup 12-digit APAAR ID checksum & synthetic registry status")
    public ApiResponse<ApaarRegistryRecord> lookupApaar(@PathVariable String apaarId) {
        if (!apaarVerificationService.isValidApaarFormatAndChecksum(apaarId)) {
            throw new BadRequestException("Invalid 12-digit APAAR ID format or Luhn checksum");
        }
        ApaarRegistryRecord record = apaarVerificationService.lookupRegistry(apaarId)
                .orElseThrow(() -> new ResourceNotFoundException("APAAR ID not found in registry: " + apaarId));
        return ApiResponse.ok(record);
    }

    @GetMapping("/apaar/verify-demographics")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT')")
    @Operation(summary = "Verify 12-digit APAAR ID and demographic attributes against APAAR/ABC adapter")
    public ApiResponse<ApaarVerificationResult> verifyDemographics(
            @RequestParam String apaarId,
            @RequestParam String fullName,
            @RequestParam LocalDate dateOfBirth,
            @RequestParam String gender
    ) {
        return ApiResponse.ok(apaarVerificationService.verifyApaar(apaarId, fullName, dateOfBirth, gender));
    }

    @PostMapping("/erp/students/batch")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Idempotent ERP/SIS batch webhook receiver for automated student sync")
    public ApiResponse<UploadBatchJob> erpBatchWebhook(
            @Valid @RequestBody ErpBatchRequest request,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        if (principal.getRole() == Role.COLLEGE_ADMINISTRATION
                && !request.getInstitutionId().equals(principal.getInstitutionId())) {
            throw new BadRequestException("Institution ID mismatch for COLLEGE_ADMINISTRATION tenant");
        }
        return ApiResponse.ok("ERP batch processed",
                studentIngestionService.processErpBatch(request, idempotencyKey, principal));
    }
}
