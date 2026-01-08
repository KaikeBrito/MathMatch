package com.example.mathmatch.modules.notifications.async;

import com.example.mathmatch.config.RedisStreamConfig;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import com.example.mathmatch.modules.notifications.service.impl.EmailNotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class RedisStreamConsumer implements StreamListener<String, ObjectRecord<String, EmailRequest>> {

    private final EmailNotificationService emailService;
    private final StringRedisTemplate redisTemplate;    

    @Override
    public void onMessage(ObjectRecord<String, EmailRequest> message) {
        EmailRequest request = message.getValue();
        
        log.info("📥 [REDIS] Processando: {} | ID: {}", request.type(), message.getId());

        try {
            switch (request.type()) {
                case "PAYMENT_CONFIRMATION" -> emailService.sendPaymentConfirmation(
                        request.to(),
                        request.params().get("studentName"),
                        request.params().get("tutorName"),
                        request.params().get("date"),
                        request.params().get("meetingLink")
                );

                case "CLASS_REMINDER" -> emailService.sendClassReminder(
                        request.to(),
                        request.params().get("studentName"),
                        request.params().get("link")
                );

                case "PASSWORD_RESET" -> emailService.sendPasswordReset(
                        request.to(),
                        request.params().get("userName"),
                        request.params().get("resetLink")
                );

                case "ACCOUNT_VERIFICATION" -> emailService.sendAccountVerification(
                        request.to(),
                        request.params().get("userName"),
                        request.params().get("verificationLink")
                );

                case "BOOKING_CANCELLATION" -> emailService.sendBookingCancellation(
                        request.to(),
                        request.params().get("studentName")
                );

                default -> {
                    log.warn("⚠️ Tipo de email desconhecido: {}", request.type());
                    acknowledge(message.getId().toString());
                    return;
                }
            }

            acknowledge(message.getId().toString());
            log.info("✅ [REDIS] ACK confirmado para ID: {}", message.getId());

        } catch (Exception e) {
            log.error("🔥 Erro ao processar mensagem {}: {}", message.getId(), e.getMessage());
        }
    }

    private void acknowledge(String messageId) {
        redisTemplate.opsForStream().acknowledge(
                RedisStreamConfig.STREAM_KEY,
                RedisStreamConfig.CONSUMER_GROUP,
                messageId
        );
    }
}