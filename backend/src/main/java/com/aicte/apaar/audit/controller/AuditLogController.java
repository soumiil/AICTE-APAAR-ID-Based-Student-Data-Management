package com.aicte.apaar.audit.controller;

import com.aicte.apaar.audit.dto.AuditLogResponse;
import com.aicte.apaar.audit.dto.ChainVerificationResponse;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.auth.entity.Role;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.dto.ApiResponse;
import com.aicte.apaar.common.exception.BadRequestException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit")
@RequiredArgsConstructor
@Tag(name = "Immutable Audit Trail", description = "Hash-chained append-only audit logs and SHA-256 chain integrity verification")
public class AuditLogController {

    private final AuditLogService auditLogService;

    @GetMapping("/logs")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "List platform-wide audit logs (SUPER_ADMIN only)")
    public ApiResponse<Page<AuditLogResponse>> getAllAuditLogs(
            @RequestParam(required = false) String actionType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ApiResponse.ok(auditLogService.getAllLogs(actionType, pageable));
    }

    @GetMapping("/institution-logs")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "List tenant-scoped audit logs for an institution")
    public ApiResponse<Page<AuditLogResponse>> getInstitutionAuditLogs(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) UUID institutionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        UUID targetInstitutionId = principal.getRole() == Role.COLLEGE_ADMINISTRATION
                ? principal.getInstitutionId()
                : institutionId;

        if (targetInstitutionId == null) {
            throw new BadRequestException("institutionId is required");
        }

        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        return ApiResponse.ok(auditLogService.getInstitutionLogs(targetInstitutionId, pageable));
    }

    @GetMapping("/verify-chain")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Verify SHA-256 hash chain integrity across an arbitrary sequence range")
    public ApiResponse<ChainVerificationResponse> verifyHashChain(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) Long fromSequence,
            @RequestParam(required = false) Long toSequence
    ) {
        ChainVerificationResponse result = auditLogService.verifyChain(fromSequence, toSequence);
        auditLogService.record(
                principal.getId(),
                principal.getEmail(),
                principal.getRole().name(),
                principal.getInstitutionId(),
                "AUDIT_CHAIN_VERIFIED",
                "AUDIT_CHAIN",
                (fromSequence == null ? "1" : fromSequence) + "-" + (toSequence == null ? "LATEST" : toSequence),
                "Chain intact=" + result.isIntact() + ", checked=" + result.getCheckedCount()
        );
        return ApiResponse.ok(result);
    }
}
