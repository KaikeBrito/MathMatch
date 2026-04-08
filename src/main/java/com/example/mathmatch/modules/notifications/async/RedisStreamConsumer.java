package com.example.mathmatch.modules.notifications.async;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamListener;
import org.springframework.stereotype.Component;

import com.example.mathmatch.config.RedisStreamConfig;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import com.example.mathmatch.modules.notifications.enums.NotificationType;
import com.example.mathmatch.modules.notifications.service.impl.EmailSenderService; // Use a nova service com Thymeleaf
import com.example.mathmatch.modules.notifications.service.impl.WebSocketNotificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class RedisStreamConsumer implements StreamListener<String, ObjectRecord<String, EmailRequest>> {

    private static final int MAX_DELIVERY_ATTEMPTS = 3;

    private final EmailSenderService emailService;
    private final StringRedisTemplate redisTemplate;
    private final WebSocketNotificationService webSocketService;
    
    @Override
    public void onMessage(ObjectRecord<String, EmailRequest> message) {
        EmailRequest request = message.getValue();
        
        log.info("📥 [REDIS] Processando evento: {}", request.type());

        try {
            Map<String, Object> templateVariables = new HashMap<>(request.params());

            emailService.sendEmail(
                request.type(),                
                request.to(),                  
                request.type().getSubject(),  
                templateVariables              
            );
            
            if (request.type() == NotificationType.PAYMENT_CONFIRMATION) {
                webSocketService.sendPaymentConfirmed(
                        request.to(), 
                        request.params().get("bookingId"), 
                        request.params().get("meetingLink")
                );
            }
            
            acknowledge(message.getId().toString());
            redisTemplate.delete(retryKey(message.getId().toString()));
            log.info("✅ [REDIS] ACK confirmado para ID: {}", message.getId());

        } catch (Exception e) {
            String messageId = message.getId().toString();
            String retryKey = retryKey(messageId);
            Long attempt = redisTemplate.opsForValue().increment(retryKey);
            redisTemplate.expire(retryKey, Duration.ofHours(24));

            if (attempt != null && attempt >= MAX_DELIVERY_ATTEMPTS) {
                log.error("🔥 [REDIS] DLQ após {} tentativas (msg {})", attempt, messageId, e);
                publishToDlq(message.getValue(), e.getMessage());
                redisTemplate.delete(retryKey);
                acknowledge(messageId);
            } else {
                log.warn("⚠️ [REDIS] Falha processando mensagem {} (tentativa {}/{}): {}",
                        messageId, attempt, MAX_DELIVERY_ATTEMPTS, e.getMessage());
            }
        }
    }

    private static String retryKey(String messageId) {
        return RedisStreamConfig.EMAIL_RETRY_KEY_PREFIX + messageId;
    }

    private void publishToDlq(EmailRequest failed, String lastError) {
        try {
            ObjectRecord<String, EmailRequest> record = StreamRecords.newRecord()
                    .ofObject(failed)
                    .withStreamKey(RedisStreamConfig.DLQ_STREAM_KEY);
            redisTemplate.opsForStream().add(record);
            log.info("📭 [REDIS] Registro enviado ao DLQ {} | type={} | error={}",
                    RedisStreamConfig.DLQ_STREAM_KEY, failed.type(), lastError);
        } catch (Exception dlqEx) {
            log.error("🔥 [REDIS] Falha ao gravar no DLQ: {}", dlqEx.getMessage(), dlqEx);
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