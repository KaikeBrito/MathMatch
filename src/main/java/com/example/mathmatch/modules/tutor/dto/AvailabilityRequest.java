package com.example.mathmatch.modules.tutor.dto;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record AvailabilityRequest(
    @NotNull(message = "A data de início é obrigatória")
    LocalDateTime start,

    @NotNull(message = "A data de fim é obrigatória")
    LocalDateTime end
) {}