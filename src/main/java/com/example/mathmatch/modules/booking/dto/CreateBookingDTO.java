package com.example.mathmatch.modules.booking.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record CreateBookingDTO(
    @NotNull(message = "O ID do slot é obrigatório")
    UUID slotId,

    @NotNull(message = "O ID do tutor é obrigatório")
    UUID tutorId
) {}