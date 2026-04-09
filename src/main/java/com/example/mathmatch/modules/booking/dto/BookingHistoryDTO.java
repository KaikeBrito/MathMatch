package com.example.mathmatch.modules.booking.dto;

import com.example.mathmatch.shared.dto.PageResponse;

public record BookingHistoryDTO(
        PageResponse<BookingResponseDTO> upcoming,
        PageResponse<BookingResponseDTO> history
) {}