package com.example.mathmatch.modules.payment.dto;

import com.example.mathmatch.modules.payment.model.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import java.util.UUID;

@Data
public class PaymentRequest {
    @NotNull
    private UUID bookingId;
    
    @NotNull
    private PaymentMethod method;
}