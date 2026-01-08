package com.example.mathmatch.modules.notifications.async;

import com.example.mathmatch.config.RedisStreamConfig;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.StreamRecords;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class RedisStreamProducer {

    private final StringRedisTemplate redisTemplate;

    public void publish(EmailRequest request) {
        ObjectRecord<String, EmailRequest> record = StreamRecords.newRecord()
                .ofObject(request)
                .withStreamKey(RedisStreamConfig.STREAM_KEY);

        redisTemplate.opsForStream().add(record);
        log.info("🚀 [REDIS] Evento publicado: {} -> {}", request.type(), request.to());
    }
}