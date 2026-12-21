package com.aicte.apaar.analytics;

import com.aicte.apaar.analytics.dto.BureauDashboardResponse;
import com.aicte.apaar.analytics.entity.AnomalyAlert;
import com.aicte.apaar.analytics.entity.HistoricalEnrollmentBaseline;
import com.aicte.apaar.analytics.repository.AnomalyAlertRepository;
import com.aicte.apaar.analytics.repository.HistoricalEnrollmentBaselineRepository;
import com.aicte.apaar.analytics.service.AnalyticsService;
import com.aicte.apaar.analytics.service.AnomalyDetectionService;
import com.aicte.apaar.analytics.service.ReportExportService;
import com.aicte.apaar.audit.entity.AuditLog;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.common.exception.BadRequestException;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.UploadBatchJob;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.student.repository.UploadBatchJobRepository;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsAndReportingTest {

    @Mock private InstitutionRepository institutionRepository;
    @Mock private HistoricalEnrollmentBaselineRepository baselineRepository;
    @Mock private StudentRecordRepository studentRecordRepository;
    @Mock private UploadBatchJobRepository uploadBatchJobRepository;
    @Mock private AnomalyAlertRepository anomalyAlertRepository;

    private AuditLogService auditLogService;
    private AnomalyDetectionService anomalyDetectionService;
    private BureauDashboardResponse stubBureauResponse;
    private ReportExportService reportExportService;

    @BeforeEach
    void setUp() {
        auditLogService = new AuditLogService(null, null) {
            @Override
            public AuditLog record(UUID actorId, String actorEmail, String actorRole, UUID institutionId,
                                   String actionType, String entityType, String entityId, String payloadSummary) {
                return null;
            }
        };
        anomalyDetectionService = new AnomalyDetectionService(
                institutionRepository, baselineRepository, studentRecordRepository,
                uploadBatchJobRepository, anomalyAlertRepository, auditLogService);
        AnalyticsService stubAnalyticsService = new AnalyticsService(
                institutionRepository, null, null, studentRecordRepository,
                uploadBatchJobRepository, null, anomalyAlertRepository, anomalyDetectionService) {
            @Override
            public BureauDashboardResponse getBureauDashboard(String academicYear) {
                return stubBureauResponse;
            }
        };
        reportExportService = new ReportExportService(stubAnalyticsService, auditLogService);
    }

    @Test
    void detectsEnrollmentSpikeZScoreHighRejectionRateAndComputesRiskScore() {
        UUID instId = UUID.randomUUID();
        Institution inst = Institution.builder().id(instId).name("DTU Delhi").aictePermanentId("1-404").build();

        when(institutionRepository.findAll()).thenReturn(List.of(inst));
        when(baselineRepository.findByInstitutionIdOrderByAcademicYearAsc(instId)).thenReturn(List.of(
                HistoricalEnrollmentBaseline.builder().institutionId(instId).academicYear("2023-24").verifiedEnrollments(100).build(),
                HistoricalEnrollmentBaseline.builder().institutionId(instId).academicYear("2024-25").verifiedEnrollments(102).build(),
                HistoricalEnrollmentBaseline.builder().institutionId(instId).academicYear("2025-26").verifiedEnrollments(98).build()
        ));
        // Current verified = 140 -> mean=100, stdDev~1.63 -> Z > 24 -> CRITICAL spike
        when(studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                instId, "2026-27", EnrollmentStatus.VERIFIED)).thenReturn(140L);
        when(studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                instId, "2026-27", EnrollmentStatus.QUARANTINED)).thenReturn(10L);

        when(uploadBatchJobRepository.findByInstitutionIdOrderByStartedAtDesc(instId)).thenReturn(List.of(
                UploadBatchJob.builder().institutionId(instId).totalRows(20).invalidRows(8).build()
        ));
        when(anomalyAlertRepository.existsByInstitutionIdAndAcademicYearAndAlertTypeAndResolvedFalse(
                any(), any(), any())).thenReturn(false);
        when(anomalyAlertRepository.save(any(AnomalyAlert.class))).thenAnswer(inv -> {
            AnomalyAlert a = inv.getArgument(0);
            if (a.getId() == null) a.setId(UUID.randomUUID());
            return a;
        });

        AnomalyAlert spikeAlert = AnomalyAlert.builder()
                .id(UUID.randomUUID()).institutionId(instId).institutionName("DTU Delhi")
                .academicYear("2026-27").alertType("ENROLLMENT_SPIKE_ZSCORE").severity("CRITICAL")
                .zScore(24.49).resolved(false).detectedAt(Instant.now()).build();
        when(anomalyAlertRepository.findByResolvedFalseOrderByDetectedAtDesc()).thenReturn(List.of(spikeAlert));
        when(anomalyAlertRepository.findByInstitutionIdOrderByDetectedAtDesc(instId)).thenReturn(List.of(spikeAlert));

        double zScore = anomalyDetectionService.computeEnrollmentZScore(instId, "2026-27");
        assertTrue(zScore >= 3.0);

        List<AnomalyAlert> alerts = anomalyDetectionService.runAnomalyScan("2026-27");
        assertFalse(alerts.isEmpty());

        double risk = anomalyDetectionService.calculateRiskScore(instId, "2026-27");
        assertTrue(risk >= 45.0 && risk <= 100.0);
        assertEquals("LOW", AnomalyDetectionService.resolveRiskBand(10.0));
        assertEquals("MEDIUM", AnomalyDetectionService.resolveRiskBand(25.0));
        assertEquals("HIGH", AnomalyDetectionService.resolveRiskBand(50.0));
        assertEquals("CRITICAL", AnomalyDetectionService.resolveRiskBand(80.0));
    }

    @Test
    void exportsValidPdfXlsxAndCsvRegulatoryReports() throws Exception {
        stubBureauResponse = BureauDashboardResponse.builder()
                .academicYear("2026-27")
                .institutionRiskLeaderboard(List.of(
                        BureauDashboardResponse.InstitutionRiskItem.builder()
                                .institutionId(UUID.randomUUID())
                                .aictePermanentId("1-101")
                                .institutionName("COEP Tech")
                                .state("Maharashtra")
                                .approvedIntake(120)
                                .verifiedAdmissions(114)
                                .zScore(0.5)
                                .riskScore(12.0)
                                .riskBand("LOW")
                                .build()
                ))
                .quotaUtilization(List.of(
                        BureauDashboardResponse.QuotaAggregateItem.builder()
                                .quotaType(QuotaType.GENERAL)
                                .sanctionedSeats(100)
                                .filledSeats(95)
                                .utilizationPercent(95.0)
                                .build()
                ))
                .anomalyAlerts(List.of())
                .build();

        byte[] pdf = reportExportService.exportReport(ReportExportService.ReportType.INTAKE_COMPLIANCE, "PDF", "2026-27", null);
        assertTrue(pdf.length > 100);
        assertEquals("%PDF-", new String(pdf, 0, 5, StandardCharsets.US_ASCII));

        byte[] xlsx = reportExportService.exportReport(ReportExportService.ReportType.QUOTA_UTILIZATION, "XLSX", "2026-27", null);
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            assertEquals("AICTE Report", wb.getSheetAt(0).getSheetName());
            assertEquals("Quota Category", wb.getSheetAt(0).getRow(2).getCell(0).getStringCellValue());
            assertEquals("GENERAL", wb.getSheetAt(0).getRow(3).getCell(0).getStringCellValue());
        }

        byte[] csv = reportExportService.exportReport(ReportExportService.ReportType.ANOMALY_AUDIT, "CSV", "2026-27", null);
        String csvText = new String(csv, StandardCharsets.UTF_8);
        assertTrue(csvText.contains("No active anomaly alerts detected."));

        // Blank format defaults safely to PDF; unsupported format throws BadRequestException
        byte[] defaultPdf = reportExportService.exportReport(ReportExportService.ReportType.INTAKE_COMPLIANCE, " ", "2026-27", null);
        assertEquals("%PDF-", new String(defaultPdf, 0, 5, StandardCharsets.US_ASCII));
        assertThrows(BadRequestException.class, () ->
                reportExportService.exportReport(ReportExportService.ReportType.INTAKE_COMPLIANCE, "XML", "2026-27", null));
    }
}
