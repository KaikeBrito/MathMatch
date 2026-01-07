package com.example.mathmatch.modules.payment.controller;

import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final PaymentService paymentService;

    /**
     * Este endpoint deve ser PÚBLICO (permitAll no SecurityConfig).
     * Recebe notificações do Gateway de Pagamento.
     */
    @PostMapping("/payment")
    public ResponseEntity<Void> handlePaymentWebhook(@RequestBody Map<String, Object> payload) {
                
        String eventId = (String) payload.getOrDefault("id", UUID.randomUUID().toString());
        String eventType = (String) payload.get("type"); 
        
        String externalReference = null;
        if (payload.containsKey("data") && payload.get("data") instanceof Map) {
            Map<?, ?> dataObj = (Map<?, ?>) payload.get("data");
            externalReference = (String) dataObj.get("id");
        } else if (payload.containsKey("id")) {
             externalReference = (String) payload.get("id");
        }

        if (eventType == null || externalReference == null) {
            log.warn("⚠️ Webhook recebido com payload inválido ou desconhecido: {}", payload);
            return ResponseEntity.ok().build(); 
        }

        log.info("🔔 [WEBHOOK] Evento: {} | ID Externo: {}", eventType, externalReference);

        WebhookEvent event = WebhookEvent.builder()
                .id(eventId) 
                .eventType(eventType)
                .externalId(externalReference) 
                .rawPayload(payload.toString())
                .build();

        paymentService.processWebhook(event);

        return ResponseEntity.ok().build();
    }
}