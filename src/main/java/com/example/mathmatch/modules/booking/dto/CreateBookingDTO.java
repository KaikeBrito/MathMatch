package com.example.mathmatch.modules.booking.dto;

import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record CreateBookingDTO(
    @NotNull(message = "O ID do slot é obrigatório")
    UUID slotId,

    @NotNull(message = "O ID do tutor é obrigatório")
    UUID tutorId
) {}