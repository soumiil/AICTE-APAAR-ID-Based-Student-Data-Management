package com.aicte.apaar.verification.controller;

import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.dto.ApiResponse;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.verification.dto.VerificationResultResponse;
import com.aicte.apaar.verification.service.VerificationPortalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/verify")
@RequiredArgsConstructor
@Tag(name = "External Verification Portal", description = "Sub-500ms consent-gated credential verification by APAAR ID, hash, or QR payload")
public class PublicVerificationController {

    private final VerificationPortalService verificationPortalService;

    @GetMapping("/{lookupKey}")
    @Operation(summary = "Verify JWS credential and DPDP consent in < 500 ms")
    public ApiResponse<VerificationResultResponse> verifyCredential(
            @PathVariable String lookupKey,
            @RequestParam(required = false) String consentToken,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String normalizedKey = lookupKey != null ? lookupKey.trim() : "";
        if (normalizedKey.isEmpty() || normalizedKey.length() > 128) {
            throw new BadRequestException("Invalid lookup key: must be between 1 and 128 characters");
        }
        String normalizedConsent = (consentToken != null && !consentToken.isBlank()) ? consentToken.trim() : null;
        String actor = principal != null ? principal.getEmail() : "PUBLIC_QR_VERIFIER";
        return ApiResponse.ok(verificationPortalService.verify(normalizedKey, normalizedConsent, actor));
    }
}
