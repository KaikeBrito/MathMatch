package com.example.mathmatch.modules.payment.controller;

import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final PaymentService paymentService;

    @PostMapping("/payment")
    public ResponseEntity<Void> handlePaymentWebhook(@RequestBody WebhookEvent event) {
        System.out.println("🔔 Webhook Recebido: " + event);
        
        paymentService.processWebhook(event);
        
        return ResponseEntity.ok().build();
    }
}