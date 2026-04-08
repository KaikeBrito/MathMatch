package com.example.mathmatch.modules.admin.dto;

import java.time.LocalDateTime;
import java.util.UUID;

import lombok.Builder;

@Builder
public record ReviewHistoryResponse(
    UUID id,
    String reviewerName,
    String previousStatus,
    String newStatus,
    String notes,
    LocalDateTime reviewedAt
) {}
