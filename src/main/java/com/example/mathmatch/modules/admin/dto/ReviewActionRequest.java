package com.example.mathmatch.modules.admin.dto;

import jakarta.validation.constraints.Size;

public record ReviewActionRequest(
    @Size(max = 1000, message = "As notas devem ter no máximo 1000 caracteres")
    String notes
) {}
