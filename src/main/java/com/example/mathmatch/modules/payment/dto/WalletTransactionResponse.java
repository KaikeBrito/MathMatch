package com.example.mathmatch.modules.payment.dto;

import java.time.LocalDateTime;
import java.util.UUID;

public record WalletTransactionResponse(
	    UUID id,
	    String type,          
	    Integer amountCents,
	    Integer balanceAfterCents,
	    String description,
	    LocalDateTime createdAt
	) {}