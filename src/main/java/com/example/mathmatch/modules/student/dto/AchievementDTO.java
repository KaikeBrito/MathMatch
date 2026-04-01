package com.example.mathmatch.modules.student.dto;

import lombok.Builder;

@Builder
public record AchievementDTO(
        String code,
        String name,
        String description,
        String earnedAt
) {}

