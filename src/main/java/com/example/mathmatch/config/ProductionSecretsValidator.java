package com.example.mathmatch.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.example.mathmatch.config.properties.JwtProperties;
import com.example.mathmatch.config.properties.PaymentProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Falha rápida em produção se segredos mínimos não estiverem configurados (env / cofre).
 */
@Component
@Profile("prod")
@Order(0)
@RequiredArgsConstructor
@Slf4j
public class ProductionSecretsValidator implements ApplicationRunner {

    private static final int MIN_JWT_SECRET_LENGTH = 32;

    private final JwtProperties jwtProperties;
    private final PaymentProperties paymentProperties;

    @Override
    public void run(ApplicationArguments args) {
        String jwtSecret = jwtProperties.getSecretKey();
        if (jwtSecret == null || jwtSecret.length() < MIN_JWT_SECRET_LENGTH) {
            throw new IllegalStateException(
                    "Em produção, application.security.jwt.secret-key deve ter pelo menos "
                            + MIN_JWT_SECRET_LENGTH + " caracteres. Use variável de ambiente ou cofre.");
        }

        if (!paymentProperties.hasWebhookAccessToken() && !paymentProperties.hasHmacSecret()) {
            throw new IllegalStateException(
                    "Em produção, configure application.payment.webhook-access-token (Asaas) "
                            + "e/ou webhook-secret para validar webhooks.");
        }

        log.info("Validação de segredos (prod): JWT length ok, webhook token/HMAC configurado.");
    }
}
