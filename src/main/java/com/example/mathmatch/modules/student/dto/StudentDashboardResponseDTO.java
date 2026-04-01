package com.example.mathmatch.modules.student.dto;

import lombok.Builder;

import java.util.List;

@Builder
public record StudentDashboardResponseDTO(
        String name,
        String grade,
        StudentStatsDTO stats,
        List<TutorCardDTO> recommendedTutors
) {}

