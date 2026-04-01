package com.example.mathmatch.modules.notifications.async;

import com.example.mathmatch.config.RedisStreamConfig;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import com.example.mathmatch.modules.notifications.enums.NotificationType;
import com.example.mathmatch.modules.notifications.service.impl.EmailSenderService;
import com.example.mathmatch.modules.notifications.service.impl.WebSocketNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisStreamConsumerTest {

    @Test
    void onMessage_shouldSendEmail_ack_andNotifyWebsocketForPaymentConfirmation() {
        EmailSenderService emailSenderService = mock(EmailSenderService.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        WebSocketNotificationService websocket = mock(WebSocketNotificationService.class);

        @SuppressWarnings("unchecked")
        org.springframework.data.redis.core.StreamOperations<String, Object, Object> ops = mock(org.springframework.data.redis.core.StreamOperations.class);
        when(redisTemplate.opsForStream()).thenReturn((org.springframework.data.redis.core.StreamOperations) ops);

        RedisStreamConsumer consumer = new RedisStreamConsumer(emailSenderService, redisTemplate, websocket);

        EmailRequest request = new EmailRequest(
                NotificationType.PAYMENT_CONFIRMATION,
                "user@test.com",
                Map.of("bookingId", "b1", "meetingLink", "link")
        );

        ObjectRecord<String, EmailRequest> record = ObjectRecord.create("mathmatch:emails", request)
                .withId(RecordId.of("1-0"));

        consumer.onMessage(record);

        verify(emailSenderService).sendEmail(eq(NotificationType.PAYMENT_CONFIRMATION), eq("user@test.com"),
                eq(NotificationType.PAYMENT_CONFIRMATION.getSubject()), any(Map.class));

        verify(websocket).sendPaymentConfirmed(eq("user@test.com"), eq("b1"), eq("link"));

        verify(ops).acknowledge(eq(RedisStreamConfig.STREAM_KEY), eq(RedisStreamConfig.CONSUMER_GROUP), eq("1-0"));
    }
}

