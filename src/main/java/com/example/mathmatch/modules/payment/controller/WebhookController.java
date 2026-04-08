package com.example.mathmatch.modules.payment.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.mathmatch.config.security.RateLimit;
import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.service.PaymentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Slf4j
@Tag(name = "Webhooks", description = "Callbacks do gateway de pagamento (uso exclusivo do provedor)")
public class WebhookController {

    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    private static final String FIELD_ID = "id";
    private static final String FIELD_OBJECT = "object";
    private static final String FIELD_STATUS = "status";
    private static final String EVENT_UNKNOWN = "UNKNOWN";

    /**
     * Este endpoint deve ser PÚBLICO (permitAll no SecurityConfig).
     * Recebe notificações do Gateway de Pagamento.
     */
    @PostMapping("/payment")
    @RateLimit(requests = 500, windowInSeconds = 60)
    public ResponseEntity<Void> handlePaymentWebhook(
            @RequestHeader(value = "asaas-access-token", required = false) String accessToken,
            @RequestHeader(value = "asaas-request-signature", required = false) String signature,
            @RequestBody String rawPayload
    ) {
        try {
            JsonNode rootNode = objectMapper.readTree(rawPayload);

            String eventId = getText(rootNode, FIELD_ID, UUID.randomUUID().toString());
            String eventType = getText(rootNode, "type", EVENT_UNKNOWN);
            
            JsonNode dataNode = rootNode.has("data") ? rootNode.get("data") : rootNode;
            
            String externalReference = getText(dataNode, FIELD_ID, null);
            if (externalReference == null && dataNode.has(FIELD_OBJECT)) {
                externalReference = getText(dataNode.get(FIELD_OBJECT), FIELD_ID, null);
            }

            String accountId = getText(rootNode, "account", null);
            if (accountId == null) {
                accountId = getText(dataNode, "account_id", null);
            }

            String payloadStatus = getText(dataNode, FIELD_STATUS, null);
            if (payloadStatus == null && dataNode.has(FIELD_OBJECT)) {
                payloadStatus = getText(dataNode.get(FIELD_OBJECT), FIELD_STATUS, null);
            }

            if (EVENT_UNKNOWN.equals(eventType) || externalReference == null) {
                log.warn("⚠️ Webhook ignorado: Payload incompleto. Type: {}, Ref: {}", eventType, externalReference);
                return ResponseEntity.ok().build(); 
            }

            log.info("🔔 [WEBHOOK] Evento: {} | Ref: {} | Acc: {}", eventType, externalReference, accountId);

            WebhookEvent event = WebhookEvent.builder()
                .id(eventId)
                .eventType(eventType)
                .externalId(externalReference)
                .accountId(accountId)
                .payloadStatus(payloadStatus)
                .build(); 
            
            paymentService.processWebhook(event, accessToken, signature, rawPayload);

            return ResponseEntity.ok().build();

        } catch (Exception e) {
            log.error("🔥 Erro ao processar webhook", e);
            return ResponseEntity.badRequest().build();
        }
    }

    private String getText(JsonNode node, String fieldName, String defaultValue) {
        if (node != null && node.has(fieldName) && !node.get(fieldName).isNull()) {
            return node.get(fieldName).asText();
        }
        return defaultValue;
    }
}