package com.example.mathmatch.modules.payment.dto;

import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import lombok.Builder;
import java.util.UUID;

@Builder
public record PaymentResponse(
    UUID paymentId,
    UUID bookingId,
    Integer amountCents,
    PaymentStatus status,
    String checkoutUrl,
    String qrCode
) {}