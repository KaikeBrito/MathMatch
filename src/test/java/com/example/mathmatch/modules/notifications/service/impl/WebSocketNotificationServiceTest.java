package com.example.mathmatch.modules.notifications.service.impl;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

@ExtendWith(MockitoExtension.class)
class WebSocketNotificationServiceTest {

    @InjectMocks
    private WebSocketNotificationService webSocketNotificationService;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Test
    @DisplayName("Deve formatar o payload e enviar a notificação para a fila privada do usuário")
    void shouldSendPaymentConfirmedNotification() {
        String userId = "uuid-do-aluno-123";
        String bookingId = "booking-456";
        String meetingUrl = "https://meet.com/sala";

        webSocketNotificationService.sendPaymentConfirmed(userId, bookingId, meetingUrl);

        verify(messagingTemplate).convertAndSendToUser(
                eq(userId),
                eq("/queue/notifications"),
                anyMap()
        );
    }
}