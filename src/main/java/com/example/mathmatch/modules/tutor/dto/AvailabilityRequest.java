package com.example.mathmatch.modules.tutor.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class AvailabilityRequest {
    @NotNull
    private LocalDateTime start;
    
    @NotNull
    private LocalDateTime end;
}