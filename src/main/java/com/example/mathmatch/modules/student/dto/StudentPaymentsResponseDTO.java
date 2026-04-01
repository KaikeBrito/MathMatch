package com.example.mathmatch.modules.student.dto;

import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import lombok.Builder;

import java.util.List;

@Builder
public record StudentPaymentsResponseDTO(
        String cpf,
        PaymentMethod preferredMethod,
        List<StudentPaymentHistoryItemDTO> history
) {}

