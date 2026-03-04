package com.example.mathmatch.modules.notifications.service.impl;

import com.example.mathmatch.modules.notifications.async.RedisStreamProducer;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import com.example.mathmatch.modules.notifications.enums.NotificationType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AsyncNotificationProducerTest {

    @InjectMocks
    private AsyncNotificationProducer notificationProducer;

    @Mock
    private RedisStreamProducer redisStreamProducer;

    @Captor
    private ArgumentCaptor<EmailRequest> emailRequestCaptor;

    private final String targetEmail = "teste@usuario.com";

    @Test
    @DisplayName("Deve enviar confirmação de pagamento com os parâmetros corretos")
    void shouldSendPaymentConfirmation() {
        notificationProducer.sendPaymentConfirmation(
                targetEmail, "João Aluno", "Maria Tutor", "25/10/2026 14:00", "http://meet.com/link"
        );

        verify(redisStreamProducer, times(1)).publish(emailRequestCaptor.capture());
        EmailRequest request = emailRequestCaptor.getValue();

        assertNotNull(request);
        assertEquals(NotificationType.PAYMENT_CONFIRMATION, request.type());
        assertEquals(targetEmail, request.to());
        
        Map<String, String> params = request.params();
        assertEquals("João Aluno", params.get("studentName"));
        assertEquals("Maria Tutor", params.get("tutorName"));
        assertEquals("25/10/2026 14:00", params.get("date"));
        assertEquals("http://meet.com/link", params.get("meetingLink"));
    }

    @Test
    @DisplayName("Deve enviar lembrete de aula com os parâmetros corretos")
    void shouldSendClassReminder() {
        notificationProducer.sendClassReminder(targetEmail, "João Aluno", "http://meet.com/aula");

        verify(redisStreamProducer, times(1)).publish(emailRequestCaptor.capture());
        EmailRequest request = emailRequestCaptor.getValue();

        assertEquals(NotificationType.CLASS_REMINDER, request.type());
        assertEquals(targetEmail, request.to());
        
        Map<String, String> params = request.params();
        assertEquals("João Aluno", params.get("studentName"));
        assertEquals("http://meet.com/aula", params.get("link"));
    }

    @Test
    @DisplayName("Deve enviar redefinição de senha com os parâmetros corretos")
    void shouldSendPasswordReset() {
        notificationProducer.sendPasswordReset(targetEmail, "João Silva", "http://reset.com/token");

        verify(redisStreamProducer, times(1)).publish(emailRequestCaptor.capture());
        EmailRequest request = emailRequestCaptor.getValue();

        assertEquals(NotificationType.PASSWORD_RESET, request.type());
        assertEquals(targetEmail, request.to());
        
        Map<String, String> params = request.params();
        assertEquals("João Silva", params.get("userName"));
        assertEquals("http://reset.com/token", params.get("resetLink"));
    }

    @Test
    @DisplayName("Deve enviar verificação de conta com os parâmetros corretos")
    void shouldSendAccountVerification() {
        notificationProducer.sendAccountVerification(targetEmail, "João Silva", "http://verify.com/token");

        verify(redisStreamProducer, times(1)).publish(emailRequestCaptor.capture());
        EmailRequest request = emailRequestCaptor.getValue();

        assertEquals(NotificationType.ACCOUNT_VERIFICATION, request.type());
        assertEquals(targetEmail, request.to());
        
        Map<String, String> params = request.params();
        assertEquals("João Silva", params.get("userName"));
        assertEquals("http://verify.com/token", params.get("verificationLink"));
    }

    @Test
    @DisplayName("Deve enviar cancelamento de reserva com os parâmetros corretos")
    void shouldSendBookingCancellation() {
        notificationProducer.sendBookingCancellation(targetEmail, "João Aluno");

        verify(redisStreamProducer, times(1)).publish(emailRequestCaptor.capture());
        EmailRequest request = emailRequestCaptor.getValue();

        assertEquals(NotificationType.BOOKING_CANCELLATION, request.type());
        assertEquals(targetEmail, request.to());
        
        Map<String, String> params = request.params();
        assertEquals("João Aluno", params.get("studentName"));
    }
}