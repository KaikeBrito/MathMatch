package com.example.mathmatch.modules.student.dto;

import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import lombok.Builder;

import java.time.LocalDateTime;
import java.util.UUID;

@Builder
public record StudentPaymentHistoryItemDTO(
        UUID paymentId,
        UUID bookingId,
        String tutorName,
        PaymentMethod method,
        Integer amountCents,
        PaymentStatus status,
        LocalDateTime createdAt
) {}

