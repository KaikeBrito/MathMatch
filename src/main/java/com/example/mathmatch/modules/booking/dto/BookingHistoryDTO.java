package com.example.mathmatch.modules.booking.dto;

import org.springframework.data.domain.Page;

import lombok.Builder;

@Builder
public record BookingHistoryDTO(
    Page<BookingResponseDTO> upcoming,
    Page<BookingResponseDTO> history   
) {}