package com.example.mathmatch.modules.notifications.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class WebSocketNotificationService {

    private final SimpMessagingTemplate messagingTemplate;

    public void sendPaymentConfirmed(String userId, String bookingId, String meetingUrl) {
        Map<String, String> payload = Map.of(
                "type", "PAYMENT_APPROVED",
                "bookingId", bookingId,
                "meetingUrl", meetingUrl,
                "message", "Seu pagamento foi aprovado! A sala já está disponível."
        );

        messagingTemplate.convertAndSendToUser(
                userId, 
                "/queue/notifications", 
                payload
        );
        
        log.info("🔔 [WebSocket] Notificação enviada para o usuário: {}", userId);
    }
}