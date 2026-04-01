package com.example.mathmatch.modules.student.dto;

import lombok.Builder;

import java.util.List;
import java.util.UUID;

@Builder
public record TutorCardDTO(
        UUID id,
        String name,
        String photoUrl,
        Double rating,
        Integer reviews,
        List<String> subjects
) {}

