package com.aicte.apaar.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class LoginResponse {
    private boolean mfaRequired;
    private String challengeToken;
    private String simulatedOtp;
    private Long mfaExpiresInSeconds;

    private String accessToken;
    private String refreshToken;
    private Long accessTokenExpiresInMs;
    private UserProfileResponse user;
}
