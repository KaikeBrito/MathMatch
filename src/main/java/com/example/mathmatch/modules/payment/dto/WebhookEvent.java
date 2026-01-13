package com.example.mathmatch.modules.payment.dto;

import java.io.Serializable;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class WebhookEvent implements Serializable {

    /**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	/**
     * ID único do EVENTO gerado pelo Gateway (ex: evt_123456).
     * Essencial para a chave de idempotência no Redis.
     */
    private String id; 

    /**
     * ID da transação/pagamento no Gateway (ex: pay_987654).
     * Usado para buscar o pagamento no nosso banco (externalReference).
     */
    private String externalId;
    
    /**
     * Tipo do evento (ex: payment.succeeded, PAYMENT_APPROVED).
     */
    private String eventType;

    /**
     * (Opcional) Armazena o JSON original para fins de auditoria/log
     * caso precise depurar o que chegou exatamente.
     */
    private String rawPayload;
    
    private String accountId;     // ID da conta conectada (tutor)
    private String payloadStatus;
}