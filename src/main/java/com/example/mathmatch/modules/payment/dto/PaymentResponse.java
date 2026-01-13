package com.example.mathmatch.modules.payment.dto;

import lombok.Builder;
import lombok.Data;
import java.util.UUID;

import com.example.mathmatch.modules.payment.enums.PaymentStatus;

@Data
@Builder
public class PaymentResponse {
    private UUID paymentId;
    private UUID bookingId;
    private Integer amountCents;
    private PaymentStatus status;
    private String checkoutUrl;
    private String qrCode;     
}