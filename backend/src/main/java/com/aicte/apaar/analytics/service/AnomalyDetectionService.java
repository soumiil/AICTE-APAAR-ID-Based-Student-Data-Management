package com.aicte.apaar.analytics.service;

import com.aicte.apaar.analytics.entity.AnomalyAlert;
import com.aicte.apaar.analytics.entity.HistoricalEnrollmentBaseline;
import com.aicte.apaar.analytics.repository.AnomalyAlertRepository;
import com.aicte.apaar.analytics.repository.HistoricalEnrollmentBaselineRepository;
import com.aicte.apaar.audit.service.AuditLogService;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.UploadBatchJob;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.student.repository.UploadBatchJobRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Pure-Java statistical anomaly detection engine computing 3-year rolling Z-scores
 * and weighted dynamic Institution Risk Scores (0-100).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnomalyDetectionService {

    private final InstitutionRepository institutionRepository;
    private final HistoricalEnrollmentBaselineRepository baselineRepository;
    private final StudentRecordRepository studentRecordRepository;
    private final UploadBatchJobRepository uploadBatchJobRepository;
    private final AnomalyAlertRepository anomalyAlertRepository;
    private final AuditLogService auditLogService;

    @Scheduled(fixedDelay = 300000, initialDelay = 60000)
    @Transactional
    public void scheduledAnomalyScan() {
        runAnomalyScan("2026-27");
    }

    @Transactional
    public List<AnomalyAlert> runAnomalyScan(String academicYear) {
        String year = (academicYear == null || academicYear.isBlank()) ? "2026-27" : academicYear.trim();
        List<Institution> institutions = institutionRepository.findAll();

        for (Institution inst : institutions) {
            double zScore = computeEnrollmentZScore(inst.getId(), year);
            if (zScore >= 2.0) {
                boolean exists = anomalyAlertRepository
                        .existsByInstitutionIdAndAcademicYearAndAlertTypeAndResolvedFalse(
                                inst.getId(), year, "ENROLLMENT_SPIKE_ZSCORE");
                if (!exists) {
                    String severity = zScore >= 3.0 ? "CRITICAL" : "HIGH";
                    AnomalyAlert alert = anomalyAlertRepository.save(AnomalyAlert.builder()
                            .institutionId(inst.getId())
                            .institutionName(inst.getName())
                            .academicYear(year)
                            .alertType("ENROLLMENT_SPIKE_ZSCORE")
                            .zScore(Math.round(zScore * 100.0) / 100.0)
                            .severity(severity)
                            .description(String.format(
                                    "Enrollment velocity spike detected for %s (Z-score=%.2f vs 3-year historical baseline).",
                                    year, zScore))
                            .resolved(false)
                            .detectedAt(Instant.now())
                            .build());
                    auditLogService.record(
                            null, "ANOMALY_ENGINE", "SYSTEM", inst.getId(),
                            "ANOMALY_SPIKE_DETECTED", "ANOMALY_ALERT", alert.getId().toString(),
                            alert.getDescription()
                    );
                }
            }

            List<UploadBatchJob> batches = uploadBatchJobRepository.findByInstitutionIdOrderByStartedAtDesc(inst.getId());
            int totalRows = batches.stream().mapToInt(UploadBatchJob::getTotalRows).sum();
            int invalidRows = batches.stream().mapToInt(UploadBatchJob::getInvalidRows).sum();
            if (totalRows >= 4 && ((double) invalidRows / totalRows) >= 0.25) {
                boolean exists = anomalyAlertRepository
                        .existsByInstitutionIdAndAcademicYearAndAlertTypeAndResolvedFalse(
                                inst.getId(), year, "HIGH_VALIDATION_REJECTION_RATE");
                if (!exists) {
                    double pct = (invalidRows * 100.0) / totalRows;
                    anomalyAlertRepository.save(AnomalyAlert.builder()
                            .institutionId(inst.getId())
                            .institutionName(inst.getName())
                            .academicYear(year)
                            .alertType("HIGH_VALIDATION_REJECTION_RATE")
                            .zScore(null)
                            .severity(pct >= 45.0 ? "HIGH" : "MEDIUM")
                            .description(String.format(
                                    "High batch validation failure rate: %.1f%% (%d/%d rows rejected/quarantined).",
                                    pct, invalidRows, totalRows))
                            .resolved(false)
                            .detectedAt(Instant.now())
                            .build());
                }
            }
        }

        return anomalyAlertRepository.findByResolvedFalseOrderByDetectedAtDesc();
    }

    @Transactional(readOnly = true)
    public double computeEnrollmentZScore(UUID institutionId, String academicYear) {
        List<HistoricalEnrollmentBaseline> baselines = baselineRepository
                .findByInstitutionIdOrderByAcademicYearAsc(institutionId);
        if (baselines.isEmpty()) {
            return 0.0;
        }

        long currentCount = studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                institutionId, academicYear, EnrollmentStatus.VERIFIED
        );

        double mean = baselines.stream()
                .mapToInt(HistoricalEnrollmentBaseline::getVerifiedEnrollments)
                .average()
                .orElse(0.0);

        double variance = baselines.stream()
                .mapToDouble(b -> Math.pow(b.getVerifiedEnrollments() - mean, 2))
                .average()
                .orElse(1.0);

        double stdDev = Math.max(Math.sqrt(variance), 1.0);
        return Math.round(((currentCount - mean) / stdDev) * 100.0) / 100.0;
    }

    @Transactional(readOnly = true)
    public double calculateRiskScore(UUID institutionId, String academicYear) {
        double zScore = Math.max(0.0, computeEnrollmentZScore(institutionId, academicYear));
        List<UploadBatchJob> batches = uploadBatchJobRepository.findByInstitutionIdOrderByStartedAtDesc(institutionId);
        int totalRows = batches.stream().mapToInt(UploadBatchJob::getTotalRows).sum();
        int invalidRows = batches.stream().mapToInt(UploadBatchJob::getInvalidRows).sum();
        double rejectionRate = totalRows > 0 ? ((double) invalidRows / totalRows) : 0.0;

        long quarantined = studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                institutionId, academicYear, EnrollmentStatus.QUARANTINED);
        long verified = studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                institutionId, academicYear, EnrollmentStatus.VERIFIED);
        double quarantineRatio = (verified + quarantined) > 0
                ? ((double) quarantined / (verified + quarantined))
                : 0.0;

        long activeAlerts = anomalyAlertRepository.findByInstitutionIdOrderByDetectedAtDesc(institutionId)
                .stream()
                .filter(a -> !a.isResolved())
                .count();

        double zComponent = Math.min(35.0, zScore * 10.0);
        double rejectionComponent = Math.min(35.0, rejectionRate * 70.0);
        double quarantineComponent = Math.min(15.0, quarantineRatio * 40.0);
        double alertComponent = Math.min(15.0, activeAlerts * 7.5);

        double score = Math.min(100.0, zComponent + rejectionComponent + quarantineComponent + alertComponent);
        return Math.round(score * 10.0) / 10.0;
    }

    public static String resolveRiskBand(double score) {
        if (score >= 70.0) return "CRITICAL";
        if (score >= 45.0) return "HIGH";
        if (score >= 20.0) return "MEDIUM";
        return "LOW";
    }

    @Transactional
    public AnomalyAlert resolveAlert(UUID alertId) {
        AnomalyAlert alert = anomalyAlertRepository.findById(alertId)
                .orElseThrow(() -> new IllegalArgumentException("Alert not found: " + alertId));
        alert.setResolved(true);
        return anomalyAlertRepository.save(alert);
    }
}
