package com.aicte.apaar.student.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;
import java.util.UUID;

@Data
public class ErpBatchRequest {
    @NotNull(message = "institutionId is required")
    private UUID institutionId;

    @NotEmpty(message = "students list cannot be empty")
    @Valid
    private List<StudentIngestionRequest> students;
}
