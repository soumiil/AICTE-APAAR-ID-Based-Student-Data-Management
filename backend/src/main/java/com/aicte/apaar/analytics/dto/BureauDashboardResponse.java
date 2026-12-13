package com.aicte.apaar.analytics.dto;

import com.aicte.apaar.analytics.entity.AnomalyAlert;
import com.aicte.apaar.institution.entity.QuotaType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BureauDashboardResponse {
    private String academicYear;
    private long totalInstitutions;
    private long totalPrograms;
    private int totalApprovedIntake;
    private int totalSanctionedSeats;
    private int totalVerifiedAdmissions;
    private double nationalFillRatePercent;
    private long pendingApprovals;
    private long quarantinedRecords;
    private long transferredCount;
    private long droppedOutCount;
    private List<StateHeatmapItem> stateHeatmap;
    private List<UniversityComplianceItem> universitySummary;
    private List<QuotaAggregateItem> quotaUtilization;
    private List<InstitutionRiskItem> institutionRiskLeaderboard;
    private List<AnomalyAlert> anomalyAlerts;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class StateHeatmapItem {
        private String state;
        private long institutionCount;
        private int approvedIntake;
        private int sanctionedSeats;
        private int verifiedAdmissions;
        private double fillRatePercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UniversityComplianceItem {
        private String universityName;
        private long institutionCount;
        private int approvedIntake;
        private int verifiedAdmissions;
        private double fillRatePercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuotaAggregateItem {
        private QuotaType quotaType;
        private int sanctionedSeats;
        private int filledSeats;
        private double utilizationPercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class InstitutionRiskItem {
        private UUID institutionId;
        private String aictePermanentId;
        private String institutionName;
        private String state;
        private int approvedIntake;
        private int verifiedAdmissions;
        private double zScore;
        private double riskScore;
        private String riskBand;
    }
}
