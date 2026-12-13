package com.aicte.apaar.institution.dto;

import com.aicte.apaar.institution.entity.ProgramLevel;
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
public class ProgramResponse {
    private UUID id;
    private UUID institutionId;
    private String programCode;
    private String programName;
    private ProgramLevel level;
    private String academicYear;
    private Integer approvedIntake;
    private List<QuotaItem> quotas;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class QuotaItem {
        private UUID id;
        private QuotaType quotaType;
        private Integer sanctionedSeats;
        private Integer filledSeats;
        private Integer remainingSeats;
    }
}
