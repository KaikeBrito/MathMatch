package com.example.mathmatch.modules.student.dto;

import lombok.Builder;

import java.util.List;

@Builder
public record StudentStatsDTO(
        long lessons,
        double hours,
        List<AchievementDTO> achievements
) {}

