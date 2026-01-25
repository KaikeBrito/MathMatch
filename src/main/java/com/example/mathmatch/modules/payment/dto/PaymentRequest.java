package com.example.mathmatch.modules.payment.dto;

import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import java.util.UUID;

public record PaymentRequest(
    UUID bookingId,
    PaymentMethod method
) {}