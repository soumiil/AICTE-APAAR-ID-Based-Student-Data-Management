package com.aicte.apaar.analytics.dto;

import com.aicte.apaar.analytics.entity.AnomalyAlert;
import com.aicte.apaar.institution.entity.QuotaType;
import com.aicte.apaar.student.entity.UploadBatchJob;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InstitutionDashboardResponse {
    private UUID institutionId;
    private String institutionName;
    private String aictePermanentId;
    private String academicYear;
    private int totalApprovedIntake;
    private int totalSanctionedSeats;
    private int totalVerifiedSeats;
    private double seatFillRatePercent;
    private long pendingApprovalCount;
    private long quarantinedCount;
    private long transferredCount;
    private long droppedOutCount;
    private double riskScore;
    private String riskBand;
    private Double enrollmentZScore;
    private List<QuotaUtilizationItem> quotaBreakdown;
    private List<ProgramFillItem> programBreakdown;
    private List<UploadBatchJob> recentBatches;
    private Map<String, Long> errorCodeBreakdown;
    private List<AnomalyAlert> activeAlerts;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuotaUtilizationItem {
        private QuotaType quotaType;
        private int sanctionedSeats;
        private int filledSeats;
        private int remainingSeats;
        private double fillPercent;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ProgramFillItem {
        private UUID programId;
        private String programCode;
        private String programName;
        private int approvedIntake;
        private int sanctionedSeats;
        private int filledSeats;
        private double fillPercent;
    }
}
