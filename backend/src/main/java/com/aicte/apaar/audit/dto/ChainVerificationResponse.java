package com.aicte.apaar.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChainVerificationResponse {
    private boolean intact;
    private long checkedCount;
    private Long fromSequence;
    private Long toSequence;
    private Long brokenAtSequence;
    private String message;
    private Instant verifiedAt;
}
