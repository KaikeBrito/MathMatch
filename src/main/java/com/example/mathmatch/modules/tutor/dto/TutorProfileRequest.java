package com.example.mathmatch.modules.tutor.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Builder;

@Builder
@JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, property = "@class")
public record TutorProfileRequest(
    @Size(max = 500, message = "A bio deve ter no máximo 500 caracteres")
    String bio,

    @Min(value = 1000, message = "O valor mínimo é R$ 10,00")
    @Max(value = 50000, message = "O valor máximo é R$ 500,00")
    Integer hourlyRateCents,

    List<String> subjects
) {}