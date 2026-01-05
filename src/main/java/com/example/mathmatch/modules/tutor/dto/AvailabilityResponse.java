package com.example.mathmatch.modules.tutor.dto;

import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class AvailabilityResponse {
    private UUID id;
    private LocalDateTime start;
    private LocalDateTime end;
    private boolean isBooked;
}