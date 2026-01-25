package com.example.mathmatch.modules.booking.dto;

import com.example.mathmatch.modules.booking.model.BookingStatus;
import lombok.Builder;
import java.time.LocalDateTime;
import java.util.UUID;

@Builder
public record BookingResponseDTO(
    UUID id,
    String tutorName,
    String studentName,
    LocalDateTime startTime,
    LocalDateTime endTime,
    Integer priceCents,
    BookingStatus status,
    String meetingUrl
) {}