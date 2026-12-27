package com.aicte.apaar.verification.controller;

import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.dto.ApiResponse;
import com.aicte.apaar.verification.dto.CredentialResponse;
import com.aicte.apaar.verification.dto.GrantConsentRequest;
import com.aicte.apaar.verification.entity.StudentConsent;
import com.aicte.apaar.verification.service.ConsentService;
import com.aicte.apaar.verification.service.CredentialService;
import com.aicte.apaar.verification.service.RsaKeyProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/credentials")
@RequiredArgsConstructor
@Tag(name = "Credentials & DPDP Consent", description = "JWS verifiable credentials, ZXing QR codes, OpenPDF certificates, and DPDP consent lifecycle")
public class CredentialAndConsentController {

    private final CredentialService credentialService;
    private final ConsentService consentService;
    private final RsaKeyProvider rsaKeyProvider;

    @PostMapping("/issue/{studentRecordId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT')")
    @Operation(summary = "Issue or retrieve RS256 JWS verifiable credential for a verified student")
    public ApiResponse<CredentialResponse> issueCredential(
            @PathVariable UUID studentRecordId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(credentialService.issueOrGetCredential(studentRecordId, principal));
    }

    @GetMapping(value = "/{studentRecordId}/qr", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT')")
    @Operation(summary = "Generate ZXing QR code PNG embedding the credential verification payload")
    public ResponseEntity<byte[]> getQrCode(
            @PathVariable UUID studentRecordId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        byte[] png = credentialService.generateQrCodePng(studentRecordId, principal);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .body(png);
    }

    @GetMapping(value = "/{studentRecordId}/certificate.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT')")
    @Operation(summary = "Download OpenPDF enrollment certificate embedding APAAR ID, Roll Number, and QR code")
    public ResponseEntity<byte[]> downloadCertificatePdf(
            @PathVariable UUID studentRecordId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        byte[] pdf = credentialService.generateCertificatePdf(studentRecordId, principal);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=aicte-apaar-certificate-" + studentRecordId + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @PostMapping("/consents")
    @PreAuthorize("hasAnyRole('STUDENT', 'SUPER_ADMIN')")
    @Operation(summary = "Grant DPDP time-bound consent for external verification")
    public ApiResponse<StudentConsent> grantConsent(
            @Valid @RequestBody GrantConsentRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("DPDP consent granted", consentService.grantConsent(request, principal));
    }

    @PostMapping("/consents/{consentId}/revoke")
    @PreAuthorize("hasAnyRole('STUDENT', 'SUPER_ADMIN')")
    @Operation(summary = "Immediately revoke DPDP consent and invalidate verification cache")
    public ApiResponse<StudentConsent> revokeConsent(
            @PathVariable UUID consentId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok("DPDP consent revoked", consentService.revokeConsent(consentId, principal));
    }

    @GetMapping("/consents/my")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "List DPDP consents granted by the authenticated student")
    public ApiResponse<List<StudentConsent>> listMyConsents(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(consentService.listConsentsForUser(principal));
    }

    @GetMapping("/consents/student/{studentRecordId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION', 'STUDENT')")
    @Operation(summary = "List DPDP consents for a specific student record")
    public ApiResponse<List<StudentConsent>> listConsentsForRecord(
            @PathVariable UUID studentRecordId,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ApiResponse.ok(consentService.listConsentsForStudentRecord(studentRecordId, principal));
    }

    @GetMapping(value = "/jwks.json", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get RS256 Public JWK for verifying JWS credential signatures")
    public ResponseEntity<String> publicJwk() {
        return ResponseEntity.ok(rsaKeyProvider.getPublicJwkJson());
    }
}
