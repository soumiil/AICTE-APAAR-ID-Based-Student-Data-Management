package com.aicte.apaar.analytics.controller;

import com.aicte.apaar.analytics.service.ReportExportService;
import com.aicte.apaar.auth.security.UserPrincipal;
import com.aicte.apaar.common.exception.BadRequestException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
@Tag(name = "Regulatory Policy Reporting", description = "Parameterized PDF, XLSX, and CSV compliance & accreditation reports")
public class ReportController {

    private final ReportExportService reportExportService;

    @GetMapping("/export")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'COLLEGE_ADMINISTRATION')")
    @Operation(summary = "Export regulatory compliance report as PDF, XLSX, or CSV")
    public ResponseEntity<byte[]> exportReport(
            @RequestParam ReportExportService.ReportType reportType,
            @RequestParam(defaultValue = "PDF") String format,
            @RequestParam(defaultValue = "2026-27") String academicYear,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        String normalizedYear = academicYear != null ? academicYear.trim() : "";
        if (!normalizedYear.matches("^\\d{4}-\\d{2}$")) {
            throw new BadRequestException("Invalid academicYear format. Expected YYYY-YY (e.g. 2026-27).");
        }
        byte[] bytes = reportExportService.exportReport(reportType, format, normalizedYear, principal);
        String ext = format.trim().toLowerCase();
        String filename = reportType.name().toLowerCase() + "-" + normalizedYear + "." + ext;

        MediaType mediaType = switch (ext) {
            case "pdf" -> MediaType.APPLICATION_PDF;
            case "xlsx" -> MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            default -> MediaType.parseMediaType("text/csv");
        };

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .contentType(mediaType)
                .body(bytes);
    }
}
