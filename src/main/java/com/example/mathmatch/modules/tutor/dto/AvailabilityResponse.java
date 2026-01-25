package com.example.mathmatch.modules.tutor.dto;

import lombok.Builder;
import java.time.LocalDateTime;
import java.util.UUID;

@Builder
public record AvailabilityResponse(
    UUID id,
    LocalDateTime start,
    LocalDateTime end,
    boolean isBooked
) {}