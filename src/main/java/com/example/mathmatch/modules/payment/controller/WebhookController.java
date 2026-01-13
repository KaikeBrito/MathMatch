package com.example.mathmatch.modules.payment.controller;

import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.service.PaymentService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;

    /**
     * Este endpoint deve ser PÚBLICO (permitAll no SecurityConfig).
     * Recebe notificações do Gateway de Pagamento.
     */
    @PostMapping("/payment")
    public ResponseEntity<Void> handlePaymentWebhook(
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestBody String rawPayload
    ) {
        try {
            JsonNode rootNode = objectMapper.readTree(rawPayload);

            String eventId = getText(rootNode, "id", UUID.randomUUID().toString());
            String eventType = getText(rootNode, "type", "UNKNOWN");
            
            JsonNode dataNode = rootNode.has("data") ? rootNode.get("data") : rootNode;
            
            String externalReference = getText(dataNode, "id", null);
            if (externalReference == null && dataNode.has("object")) {
                externalReference = getText(dataNode.get("object"), "id", null);
            }

            String accountId = getText(rootNode, "account", null);
            if (accountId == null) {
                accountId = getText(dataNode, "account_id", null);
            }

            String payloadStatus = getText(dataNode, "status", null);
            if (payloadStatus == null && dataNode.has("object")) {
                payloadStatus = getText(dataNode.get("object"), "status", null);
            }

            if ("UNKNOWN".equals(eventType) || externalReference == null) {
                log.warn("⚠️ Webhook ignorado: Payload incompleto. Type: {}, Ref: {}", eventType, externalReference);
                return ResponseEntity.ok().build(); 
            }

            log.info("🔔 [WEBHOOK] Evento: {} | Ref: {} | Acc: {}", eventType, externalReference, accountId);

            WebhookEvent event = new WebhookEvent();
            event.setId(eventId);
            event.setEventType(eventType);
            event.setExternalId(externalReference);
            event.setAccountId(accountId);          
            event.setPayloadStatus(payloadStatus);  
            
            paymentService.processWebhook(event, signature, rawPayload);

            return ResponseEntity.ok().build();

        } catch (Exception e) {
            log.error("🔥 Erro ao processar webhook: {}", e.getMessage());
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