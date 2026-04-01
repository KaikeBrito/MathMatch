package com.example.mathmatch.modules.student.dto;

import jakarta.validation.constraints.Size;
import lombok.Builder;

import java.util.List;

@Builder
public record UpdateStudentProfileRequestDTO(
        @Size(max = 50, message = "O campo grade deve ter no máximo 50 caracteres")
        String grade,
        List<String> subjectsInterest
) {}

