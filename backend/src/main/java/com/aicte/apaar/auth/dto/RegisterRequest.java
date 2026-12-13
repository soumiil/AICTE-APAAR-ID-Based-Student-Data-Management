package com.aicte.apaar.auth.dto;

import com.aicte.apaar.auth.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.UUID;

@Data
public class RegisterRequest {
    @NotBlank(message = "Full name is required")
    @Size(min = 2, max = 150, message = "Full name must be between 2 and 150 characters")
    private String fullName;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 100, message = "Password must be at least 8 characters")
    private String password;

    @Pattern(regexp = "^(\\+?\\d{10,15})?$", message = "Invalid phone number format")
    private String phone;

    @NotNull(message = "Role is required")
    private Role role;

    private UUID institutionId;

    @Pattern(regexp = "^(\\d{12})?$", message = "APAAR ID must be exactly 12 digits")
    private String apaarId;

    private String organizationName;

    private Boolean enableMfa;
}
