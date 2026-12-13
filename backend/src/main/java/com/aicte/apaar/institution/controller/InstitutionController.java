package com.aicte.apaar.institution.controller;

import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.dto.ApiResponse;
import com.aicte.apaar.institution.dto.InstitutionRequest;
import com.aicte.apaar.institution.dto.ProgramRequest;
import com.aicte.apaar.institution.dto.ProgramResponse;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.service.InstitutionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/institutions")
@RequiredArgsConstructor
@Tag(name = "Institutions & Quotas", description = "AICTE institutions, approved programs, and General/Supernumerary/Foreign quota management")
public class InstitutionController {

    private final InstitutionService institutionService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List all AICTE institutions")
    public ApiResponse<List<Institution>> listInstitutions() {
        return ApiResponse.ok(institutionService.listAllInstitutions());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'STUDENT', 'EXTERNAL_VERIFIER') or @tenantSecurity.canAccessInstitution(#id)")
    @Operation(summary = "Get institution details")
    public ApiResponse<Institution> getInstitution(@PathVariable UUID id) {
        return ApiResponse.ok(institutionService.getInstitution(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Register a new AICTE approved institution (SUPER_ADMIN only)")
    public ResponseEntity<ApiResponse<Institution>> createInstitution(
            @Valid @RequestBody InstitutionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Institution created", institutionService.createInstitution(request, principal)));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Update institution details (SUPER_ADMIN only)")
    public ApiResponse<Institution> updateInstitution(
            @PathVariable UUID id,
            @Valid @RequestBody InstitutionRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Institution updated", institutionService.updateInstitution(id, request, principal));
    }

    @GetMapping("/{id}/programs")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List programs and seat-fill quotas for an institution")
    public ApiResponse<List<ProgramResponse>> listPrograms(@PathVariable UUID id) {
        return ApiResponse.ok(institutionService.listPrograms(id));
    }

    @PostMapping("/{id}/programs")
    @PreAuthorize("@tenantSecurity.canAccessInstitution(#id)")
    @Operation(summary = "Create an approved program with quota allocations (tenant-scoped)")
    public ResponseEntity<ApiResponse<ProgramResponse>> createProgram(
            @PathVariable UUID id,
            @Valid @RequestBody ProgramRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Program created", institutionService.createProgram(id, request, principal)));
    }

    @PutMapping("/{id}/programs/{programId}/quotas")
    @PreAuthorize("@tenantSecurity.canAccessInstitution(#id)")
    @Operation(summary = "Update quota seat caps for a program (tenant-scoped)")
    public ApiResponse<ProgramResponse> updateQuotas(
            @PathVariable UUID id,
            @PathVariable UUID programId,
            @Valid @RequestBody List<ProgramRequest.QuotaAllocationDto> quotas,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("Quotas updated",
                institutionService.updateProgramQuotas(id, programId, quotas, principal));
    }
}
