package com.aicte.apaar.analytics.service;

import com.aicte.apaar.analytics.dto.BureauDashboardResponse;
import com.aicte.apaar.analytics.dto.InstitutionDashboardResponse;
import com.aicte.apaar.analytics.entity.AnomalyAlert;
import com.aicte.apaar.analytics.repository.AnomalyAlertRepository;
import com.aicte.apaar.common.exception.ResourceNotFoundException;
import com.aicte.apaar.institution.entity.Institution;
import com.aicte.apaar.institution.entity.Program;
import com.aicte.apaar.institution.entity.ProgramQuota;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.institution.repository.InstitutionRepository;
import com.aicte.apaar.institution.repository.ProgramQuotaRepository;
import com.aicte.apaar.institution.repository.ProgramRepository;
import com.aicte.apaar.student.entity.EnrollmentStatus;
import com.aicte.apaar.student.entity.UploadBatchError;
import com.aicte.apaar.student.entity.UploadBatchJob;
import com.aicte.apaar.student.repository.StudentRecordRepository;
import com.aicte.apaar.student.repository.UploadBatchErrorRepository;
import com.aicte.apaar.student.repository.UploadBatchJobRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final InstitutionRepository institutionRepository;
    private final ProgramRepository programRepository;
    private final ProgramQuotaRepository programQuotaRepository;
    private final StudentRecordRepository studentRecordRepository;
    private final UploadBatchJobRepository uploadBatchJobRepository;
    private final UploadBatchErrorRepository uploadBatchErrorRepository;
    private final AnomalyAlertRepository anomalyAlertRepository;
    private final AnomalyDetectionService anomalyDetectionService;

    @Transactional(readOnly = true)
    public InstitutionDashboardResponse getInstitutionDashboard(UUID institutionId, String academicYear) {
        String year = (academicYear == null || academicYear.isBlank()) ? "2026-27" : academicYear.trim();
        Institution inst = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new ResourceNotFoundException("Institution not found: " + institutionId));

        List<Program> programs = programRepository.findByInstitutionId(institutionId).stream()
                .filter(p -> p.getAcademicYear().equalsIgnoreCase(year))
                .toList();

        List<UUID> programIds = programs.stream().map(Program::getId).toList();
        List<ProgramQuota> allQuotas = programIds.isEmpty() ? List.of() : programQuotaRepository.findByProgramIdIn(programIds);

        Map<QuotaType, int[]> quotaAgg = new EnumMap<>(QuotaType.class);
        Map<UUID, List<ProgramQuota>> quotasByProg = new HashMap<>();
        for (ProgramQuota q : allQuotas) {
            quotasByProg.computeIfAbsent(q.getProgramId(), k -> new ArrayList<>()).add(q);
            int[] pair = quotaAgg.computeIfAbsent(q.getQuotaType(), k -> new int[2]);
            pair[0] += q.getSanctionedSeats();
            pair[1] += q.getFilledSeats();
        }

        List<InstitutionDashboardResponse.QuotaUtilizationItem> quotaBreakdown = quotaAgg.entrySet().stream()
                .map(e -> {
                    int sanc = e.getValue()[0];
                    int fill = e.getValue()[1];
                    double pct = sanc > 0 ? Math.round((fill * 1000.0) / sanc) / 10.0 : 0.0;
                    return InstitutionDashboardResponse.QuotaUtilizationItem.builder()
                            .quotaType(e.getKey())
                            .sanctionedSeats(sanc)
                            .filledSeats(fill)
                            .remainingSeats(Math.max(0, sanc - fill))
                            .fillPercent(pct)
                            .build();
                })
                .sorted(Comparator.comparing(q -> q.getQuotaType().name()))
                .toList();

        List<InstitutionDashboardResponse.ProgramFillItem> programBreakdown = programs.stream()
                .map(p -> {
                    List<ProgramQuota> pQuotas = quotasByProg.getOrDefault(p.getId(), List.of());
                    int sanc = pQuotas.stream().mapToInt(ProgramQuota::getSanctionedSeats).sum();
                    int fill = pQuotas.stream().mapToInt(ProgramQuota::getFilledSeats).sum();
                    double pct = sanc > 0 ? Math.round((fill * 1000.0) / sanc) / 10.0 : 0.0;
                    return InstitutionDashboardResponse.ProgramFillItem.builder()
                            .programId(p.getId())
                            .programCode(p.getProgramCode())
                            .programName(p.getProgramName())
                            .approvedIntake(p.getApprovedIntake())
                            .sanctionedSeats(sanc)
                            .filledSeats(fill)
                            .fillPercent(pct)
                            .build();
                })
                .toList();

        int totalIntake = programs.stream().mapToInt(Program::getApprovedIntake).sum();
        int totalSanctioned = allQuotas.stream().mapToInt(ProgramQuota::getSanctionedSeats).sum();
        int totalFilled = allQuotas.stream().mapToInt(ProgramQuota::getFilledSeats).sum();
        double fillRate = totalSanctioned > 0 ? Math.round((totalFilled * 1000.0) / totalSanctioned) / 10.0 : 0.0;

        long pending = studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                institutionId, year, EnrollmentStatus.PENDING_INSTITUTION_APPROVAL);
        long quarantined = studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                institutionId, year, EnrollmentStatus.QUARANTINED);
        long transferred = studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                institutionId, year, EnrollmentStatus.TRANSFERRED);
        long dropped = studentRecordRepository.countByInstitutionIdAndAcademicYearAndEnrollmentStatus(
                institutionId, year, EnrollmentStatus.DROPPED_OUT);

        List<UploadBatchJob> batches = uploadBatchJobRepository.findByInstitutionIdOrderByStartedAtDesc(institutionId);
        Map<String, Long> errorCodeBreakdown = new TreeMap<>();
        for (UploadBatchJob b : batches) {
            for (UploadBatchError err : uploadBatchErrorRepository.findByBatchJobIdOrderByRowNumberAsc(b.getId())) {
                errorCodeBreakdown.merge(err.getRuleCode(), 1L, Long::sum);
            }
        }

        double riskScore = anomalyDetectionService.calculateRiskScore(institutionId, year);
        double zScore = anomalyDetectionService.computeEnrollmentZScore(institutionId, year);
        List<AnomalyAlert> alerts = anomalyAlertRepository.findByInstitutionIdOrderByDetectedAtDesc(institutionId)
                .stream().filter(a -> !a.isResolved()).toList();

        return InstitutionDashboardResponse.builder()
                .institutionId(institutionId)
                .institutionName(inst.getName())
                .aictePermanentId(inst.getAictePermanentId())
                .academicYear(year)
                .totalApprovedIntake(totalIntake)
                .totalSanctionedSeats(totalSanctioned)
                .totalVerifiedSeats(totalFilled)
                .seatFillRatePercent(fillRate)
                .pendingApprovalCount(pending)
                .quarantinedCount(quarantined)
                .transferredCount(transferred)
                .droppedOutCount(dropped)
                .riskScore(riskScore)
                .riskBand(AnomalyDetectionService.resolveRiskBand(riskScore))
                .enrollmentZScore(zScore)
                .quotaBreakdown(quotaBreakdown)
                .programBreakdown(programBreakdown)
                .recentBatches(batches.stream().limit(10).toList())
                .errorCodeBreakdown(errorCodeBreakdown)
                .activeAlerts(alerts)
                .build();
    }

    @Transactional(readOnly = true)
    public BureauDashboardResponse getBureauDashboard(String academicYear) {
        String year = (academicYear == null || academicYear.isBlank()) ? "2026-27" : academicYear.trim();
        List<Institution> institutions = institutionRepository.findAll();
        List<Program> allPrograms = programRepository.findAll().stream()
                .filter(p -> p.getAcademicYear().equalsIgnoreCase(year))
                .toList();
        List<UUID> progIds = allPrograms.stream().map(Program::getId).toList();
        List<ProgramQuota> allQuotas = progIds.isEmpty() ? List.of() : programQuotaRepository.findByProgramIdIn(progIds);

        Map<UUID, List<Program>> programsByInst = allPrograms.stream()
                .collect(Collectors.groupingBy(Program::getInstitutionId));
        Map<UUID, List<ProgramQuota>> quotasByProgram = allQuotas.stream()
                .collect(Collectors.groupingBy(ProgramQuota::getProgramId));

        Map<String, int[]> stateAgg = new TreeMap<>(); // [instCount, intake, sanctioned, filled]
        Map<String, int[]> uniAgg = new TreeMap<>();   // [instCount, intake, filled]
        List<BureauDashboardResponse.InstitutionRiskItem> riskLeaderboard = new ArrayList<>();

        int totalIntake = 0;
        int totalSanctioned = 0;
        int totalVerified = 0;

        for (Institution inst : institutions) {
            List<Program> instProgs = programsByInst.getOrDefault(inst.getId(), List.of());
            int instIntake = instProgs.stream().mapToInt(Program::getApprovedIntake).sum();
            int instSanc = 0;
            int instFill = 0;
            for (Program p : instProgs) {
                for (ProgramQuota q : quotasByProgram.getOrDefault(p.getId(), List.of())) {
                    instSanc += q.getSanctionedSeats();
                    instFill += q.getFilledSeats();
                }
            }
            totalIntake += instIntake;
            totalSanctioned += instSanc;
            totalVerified += instFill;

            int[] st = stateAgg.computeIfAbsent(inst.getState(), k -> new int[4]);
            st[0] += 1;
            st[1] += instIntake;
            st[2] += instSanc;
            st[3] += instFill;

            int[] un = uniAgg.computeIfAbsent(inst.getUniversityName(), k -> new int[3]);
            un[0] += 1;
            un[1] += instIntake;
            un[2] += instFill;

            double risk = anomalyDetectionService.calculateRiskScore(inst.getId(), year);
            double zScore = anomalyDetectionService.computeEnrollmentZScore(inst.getId(), year);
            riskLeaderboard.add(BureauDashboardResponse.InstitutionRiskItem.builder()
                    .institutionId(inst.getId())
                    .aictePermanentId(inst.getAictePermanentId())
                    .institutionName(inst.getName())
                    .state(inst.getState())
                    .approvedIntake(instIntake)
                    .verifiedAdmissions(instFill)
                    .zScore(zScore)
                    .riskScore(risk)
                    .riskBand(AnomalyDetectionService.resolveRiskBand(risk))
                    .build());
        }

        riskLeaderboard.sort(Comparator.comparingDouble(BureauDashboardResponse.InstitutionRiskItem::getRiskScore).reversed());

        List<BureauDashboardResponse.StateHeatmapItem> stateHeatmap = stateAgg.entrySet().stream()
                .map(e -> {
                    int[] v = e.getValue();
                    double pct = v[2] > 0 ? Math.round((v[3] * 1000.0) / v[2]) / 10.0 : 0.0;
                    return BureauDashboardResponse.StateHeatmapItem.builder()
                            .state(e.getKey())
                            .institutionCount(v[0])
                            .approvedIntake(v[1])
                            .sanctionedSeats(v[2])
                            .verifiedAdmissions(v[3])
                            .fillRatePercent(pct)
                            .build();
                })
                .toList();

        List<BureauDashboardResponse.UniversityComplianceItem> uniSummary = uniAgg.entrySet().stream()
                .map(e -> {
                    int[] v = e.getValue();
                    double pct = v[1] > 0 ? Math.round((v[2] * 1000.0) / v[1]) / 10.0 : 0.0;
                    return BureauDashboardResponse.UniversityComplianceItem.builder()
                            .universityName(e.getKey())
                            .institutionCount(v[0])
                            .approvedIntake(v[1])
                            .verifiedAdmissions(v[2])
                            .fillRatePercent(pct)
                            .build();
                })
                .toList();

        Map<QuotaType, int[]> quotaAgg = new EnumMap<>(QuotaType.class);
        for (ProgramQuota q : allQuotas) {
            int[] pair = quotaAgg.computeIfAbsent(q.getQuotaType(), k -> new int[2]);
            pair[0] += q.getSanctionedSeats();
            pair[1] += q.getFilledSeats();
        }

        List<BureauDashboardResponse.QuotaAggregateItem> quotaUtilization = quotaAgg.entrySet().stream()
                .map(e -> {
                    int sanc = e.getValue()[0];
                    int fill = e.getValue()[1];
                    double pct = sanc > 0 ? Math.round((fill * 1000.0) / sanc) / 10.0 : 0.0;
                    return BureauDashboardResponse.QuotaAggregateItem.builder()
                            .quotaType(e.getKey())
                            .sanctionedSeats(sanc)
                            .filledSeats(fill)
                            .utilizationPercent(pct)
                            .build();
                })
                .sorted(Comparator.comparing(q -> q.getQuotaType().name()))
                .toList();

        double nationalFill = totalSanctioned > 0 ? Math.round((totalVerified * 1000.0) / totalSanctioned) / 10.0 : 0.0;

        return BureauDashboardResponse.builder()
                .academicYear(year)
                .totalInstitutions(institutions.size())
                .totalPrograms(allPrograms.size())
                .totalApprovedIntake(totalIntake)
                .totalSanctionedSeats(totalSanctioned)
                .totalVerifiedAdmissions(totalVerified)
                .nationalFillRatePercent(nationalFill)
                .pendingApprovals(studentRecordRepository.countByEnrollmentStatus(EnrollmentStatus.PENDING_INSTITUTION_APPROVAL))
                .quarantinedRecords(studentRecordRepository.countByEnrollmentStatus(EnrollmentStatus.QUARANTINED))
                .transferredCount(studentRecordRepository.countByEnrollmentStatus(EnrollmentStatus.TRANSFERRED))
                .droppedOutCount(studentRecordRepository.countByEnrollmentStatus(EnrollmentStatus.DROPPED_OUT))
                .stateHeatmap(stateHeatmap)
                .universitySummary(uniSummary)
                .quotaUtilization(quotaUtilization)
                .institutionRiskLeaderboard(riskLeaderboard)
                .anomalyAlerts(anomalyAlertRepository.findAllByOrderByDetectedAtDesc())
                .build();
    }
}
