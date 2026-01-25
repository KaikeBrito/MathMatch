package com.example.mathmatch.modules.payment.dto;

import lombok.Builder;
import java.io.Serializable;

@Builder
public record WebhookEvent(
    String id,            // ID do evento (evt_...)
    String externalId,    // ID do pagamento (pay_...)
    String eventType,     // PAYMENT_APPROVED, etc
    String rawPayload,    // JSON original
    String accountId,     // ID da conta conectada (split)
    String payloadStatus  // Status textual
) implements Serializable {
    // Em records, serialVersionUID deve ser estático se for declarado
    private static final long serialVersionUID = 1L;
}