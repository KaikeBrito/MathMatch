package com.example.mathmatch.config.properties;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "application.payment")
@Validated
@Getter
@Setter
public class PaymentProperties {

    @Positive
    private double platformFeePercentage;

    /**
     * Segredo compartilhado para validação HMAC do header {@code asaas-request-signature} (legado / gateways custom).
     * Configure junto com o valor enviado no header ou deixe vazio se usar apenas {@link #webhookAccessToken}.
     */
    private String webhookSecret;

    /**
     * Token configurado no painel Asaas (integrações, mecanismo de autenticação). Asaas envia em {@code asaas-access-token}.
     * É o mecanismo document oficial para autenticar webhooks.
     */
    private String webhookAccessToken;

    public boolean hasHmacSecret() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    public boolean hasWebhookAccessToken() {
        return webhookAccessToken != null && !webhookAccessToken.isBlank();
    }

    @AssertTrue(message = "Configure application.payment.webhook-access-token (Asaas) e/ou webhook-secret (HMAC)")
    private boolean isWebhookSecurityConfigured() {
        return hasWebhookAccessToken() || hasHmacSecret();
    }
}
