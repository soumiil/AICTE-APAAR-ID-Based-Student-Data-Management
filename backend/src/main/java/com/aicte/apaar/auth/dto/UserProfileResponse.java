package com.aicte.apaar.auth.dto;

import com.aicte.apaar.auth.entity.Role;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserProfileResponse {
    private UUID id;
    private String fullName;
    private String email;
    private String phone;
    private Role role;
    private UUID institutionId;
    private String apaarIdMasked;
    private String organizationName;
    private boolean mfaEnabled;
    private boolean active;
    private Instant createdAt;
}
