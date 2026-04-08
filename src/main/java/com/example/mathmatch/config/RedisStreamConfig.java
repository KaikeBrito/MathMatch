package com.example.mathmatch.config;

import com.example.mathmatch.modules.notifications.async.RedisStreamConsumer;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;

import java.time.Duration;
import java.util.UUID;

@Configuration
@Profile("!test")
@RequiredArgsConstructor
@Slf4j
public class RedisStreamConfig {

    public static final String STREAM_KEY = "mathmatch:emails";
    public static final String DLQ_STREAM_KEY = "mathmatch:emails:dlq";
    public static final String CONSUMER_GROUP = "email-group";

    /** Prefixo Redis para contagem de tentativas antes de enviar ao DLQ. */
    public static final String EMAIL_RETRY_KEY_PREFIX = "mathmatch:email:retry:";

    @Bean
    public StreamMessageListenerContainer<String, ObjectRecord<String, EmailRequest>> streamMessageListenerContainer(
            RedisConnectionFactory factory,
            RedisStreamConsumer streamListener) {

        var options = StreamMessageListenerContainer.StreamMessageListenerContainerOptions
                .builder()
                .pollTimeout(Duration.ofSeconds(1)) // Poll de 1s
                .targetType(EmailRequest.class)
                .build();

        var container = StreamMessageListenerContainer.create(factory, options);

        initStreamGroup(factory);

        String consumerName = "consumer-" + UUID.randomUUID().toString().substring(0, 8);
        log.info("📡 [REDIS] Consumer registrado: {}", consumerName);

        container.receive(
                Consumer.from(CONSUMER_GROUP, consumerName),
                StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()),
                streamListener
        );

        container.start();
        
        return container;
    }

    private void initStreamGroup(RedisConnectionFactory factory) {
        try {
            factory.getConnection()
                   .streamCommands()
                   .xGroupCreate(STREAM_KEY.getBytes(), CONSUMER_GROUP, ReadOffset.from("0-0"), true);
            log.info("✅ [REDIS] Grupo '{}' inicializado.", CONSUMER_GROUP);
        } catch (RedisSystemException e) {
            if (e.getRootCause() != null && e.getRootCause().getMessage().contains("BUSYGROUP")) {
                log.debug("ℹ️ [REDIS] Grupo já existente.");
            } else {
                log.warn("⚠️ [REDIS] Tentativa de criar grupo retornou: {}", e.getMessage());
            }
        } catch (Exception e) {
            log.error("🔥 [REDIS] Erro inesperado ao inicializar grupo", e);
        }
    }
}