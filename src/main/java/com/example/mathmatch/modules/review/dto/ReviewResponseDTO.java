package com.example.mathmatch.modules.review.dto;

import lombok.Builder;
import java.time.LocalDateTime;
import java.util.UUID;

@Builder
public record ReviewResponseDTO(
    UUID id,
    String studentName,
    Integer rating,
    String comment,
    LocalDateTime createdAt
) {}