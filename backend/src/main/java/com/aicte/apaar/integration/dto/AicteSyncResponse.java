package com.aicte.apaar.integration.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AicteSyncResponse {
    private String direction; // PULL or PUSH
    private String academicYear;
    private int institutionsSynced;
    private int programsSynced;
    private int verifiedEnrollmentsPushed;
    private String status;
    private String message;
    private List<String> details;
    private Instant syncedAt;
}
