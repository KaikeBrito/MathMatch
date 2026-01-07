package com.example.mathmatch.modules.booking.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.UUID;

@Data
public class CreateBookingDTO {
	@NotNull(message = "O ID do slot é obrigatório")
    private UUID slotId;

    @NotNull(message = "O ID do tutor é obrigatório")
    private UUID TutorId;
}