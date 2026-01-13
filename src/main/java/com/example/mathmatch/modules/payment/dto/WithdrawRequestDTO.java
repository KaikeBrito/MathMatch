package com.example.mathmatch.modules.payment.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record WithdrawRequestDTO(
	    @NotNull(message = "O valor é obrigatório")
	    @Min(value = 5000, message = "O valor mínimo para saque é R$ 50,00")
	    Integer amountCents
	) {}