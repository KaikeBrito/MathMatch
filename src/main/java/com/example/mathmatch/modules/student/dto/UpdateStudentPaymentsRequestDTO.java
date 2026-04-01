package com.example.mathmatch.modules.student.dto;

import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

@Builder
public record UpdateStudentPaymentsRequestDTO(
        @NotNull(message = "preferredMethod é obrigatório")
        PaymentMethod preferredMethod
) {}

