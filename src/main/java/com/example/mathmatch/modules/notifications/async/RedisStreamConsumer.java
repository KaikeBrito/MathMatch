package com.example.mathmatch.modules.notifications.async;

import java.util.HashMap;
import java.util.Map;

import org.springframework.data.redis.connection.stream.ObjectRecord;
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

    private final EmailSenderService emailService;
    private final StringRedisTemplate redisTemplate;
    private final WebSocketNotificationService webSocketService;
    
    @Override
    public void onMessage(ObjectRecord<String, EmailRequest> message) {
        EmailRequest request = message.getValue();
        
        log.info("📥 [REDIS] Processando evento: {} | Para: {}", request.type(), request.to());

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
            log.info("✅ [REDIS] ACK confirmado para ID: {}", message.getId());

        } catch (Exception e) {
            log.error("🔥 Erro fatal ao processar mensagem {}: {}", message.getId(), e.getMessage());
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