package com.example.mathmatch.modules.booking.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.UUID;

@Data
public class CreateBookingDTO {
    @NotNull
    private UUID slotId;
}