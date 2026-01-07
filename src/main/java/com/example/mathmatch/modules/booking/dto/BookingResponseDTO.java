package com.example.mathmatch.modules.booking.dto;

import com.example.mathmatch.modules.booking.model.BookingStatus;
import lombok.Builder;
import lombok.Data;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class BookingResponseDTO {
    private UUID id;
    private String tutorName;
    private String studentName;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Integer priceCents;
    private BookingStatus status;
    private String meetingUrl;
}