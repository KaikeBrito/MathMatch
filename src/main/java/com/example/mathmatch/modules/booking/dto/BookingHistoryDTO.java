package com.example.mathmatch.modules.booking.dto;

import java.util.List;

import lombok.Builder;

@Builder
public record BookingHistoryDTO(
    List<BookingResponseDTO> upcoming,
    List<BookingResponseDTO> history   
) {}