package com.aicte.apaar.institution.dto;

import com.aicte.apaar.institution.entity.ProgramLevel;
import com.aicte.apaar.institution.entity.QuotaType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class ProgramRequest {
    @NotBlank(message = "Program code is required")
    private String programCode;

    @NotBlank(message = "Program name is required")
    private String programName;

    @NotNull(message = "Program level is required")
    private ProgramLevel level;

    @NotBlank(message = "Academic year is required")
    private String academicYear;

    @NotNull(message = "Approved intake is required")
    @Min(value = 1, message = "Approved intake must be at least 1")
    private Integer approvedIntake;

    @Valid
    private List<QuotaAllocationDto> quotas;

    @Data
    public static class QuotaAllocationDto {
        @NotNull(message = "Quota type is required")
        private QuotaType quotaType;

        @NotNull(message = "Sanctioned seats is required")
        @Min(value = 0, message = "Sanctioned seats cannot be negative")
        private Integer sanctionedSeats;
    }
}
