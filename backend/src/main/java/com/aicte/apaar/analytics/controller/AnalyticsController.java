package com.aicte.apaar.analytics.controller;

import com.aicte.apaar.analytics.dto.BureauDashboardResponse;
import com.aicte.apaar.analytics.dto.InstitutionDashboardResponse;
import com.aicte.apaar.analytics.entity.AnomalyAlert;
import com.aicte.apaar.analytics.service.AnalyticsService;
import com.aicte.apaar.analytics.service.AnomalyDetectionService;
import com.aicte.apaar.common.dto.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/analytics")
@RequiredArgsConstructor
@Tag(name = "Analytics & Anomaly Detection", description = "Institution & AICTE Bureau dashboards, Z-score anomaly scanner, and Institution Risk Scores")
public class AnalyticsController {

    private final AnalyticsService analyticsService;
    private final AnomalyDetectionService anomalyDetectionService;

    @GetMapping("/institution/{institutionId}")
    @PreAuthorize("@tenantSecurity.canAccessInstitution(#institutionId)")
    @Operation(summary = "Get institution seat-fill ratios, error breakdown, batches, and risk score")
    public ApiResponse<InstitutionDashboardResponse> getInstitutionDashboard(
            @PathVariable UUID institutionId,
            @RequestParam(defaultValue = "2026-27") String academicYear
    ) {
        return ApiResponse.ok(analyticsService.getInstitutionDashboard(institutionId, academicYear));
    }

    @GetMapping("/bureau")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Get AICTE Regulation Bureau national/state/university compliance & risk dashboard")
    public ApiResponse<BureauDashboardResponse> getBureauDashboard(
            @RequestParam(defaultValue = "2026-27") String academicYear
    ) {
        return ApiResponse.ok(analyticsService.getBureauDashboard(academicYear));
    }

    @PostMapping("/anomaly-scan")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Trigger statistical Z-score & validation rejection anomaly scan")
    public ApiResponse<List<AnomalyAlert>> runAnomalyScan(
            @RequestParam(defaultValue = "2026-27") String academicYear
    ) {
        return ApiResponse.ok("Anomaly scan completed", anomalyDetectionService.runAnomalyScan(academicYear));
    }

    @PostMapping("/anomalies/{alertId}/resolve")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Operation(summary = "Mark an anomaly alert as resolved")
    public ApiResponse<AnomalyAlert> resolveAlert(@PathVariable UUID alertId) {
        return ApiResponse.ok("Anomaly alert resolved", anomalyDetectionService.resolveAlert(alertId));
    }
}
