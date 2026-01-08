package com.example.mathmatch.config;

import com.example.mathmatch.modules.notifications.async.RedisStreamConsumer;
import com.example.mathmatch.modules.notifications.dto.EmailRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.ObjectRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.data.redis.stream.Subscription;

import java.time.Duration;

@Configuration
@RequiredArgsConstructor
public class RedisStreamConfig {

    public static final String STREAM_KEY = "mathmatch:emails";
    public static final String CONSUMER_GROUP = "email-group";

    @Bean
    public Subscription emailSubscription(
            RedisConnectionFactory factory,
            RedisStreamConsumer streamListener) {

        StreamMessageListenerContainer.StreamMessageListenerContainerOptions<String, ObjectRecord<String, EmailRequest>> options =
                StreamMessageListenerContainer.StreamMessageListenerContainerOptions
                        .builder()
                        .pollTimeout(Duration.ofSeconds(1))
                        .targetType(EmailRequest.class)
                        .build();

        StreamMessageListenerContainer<String, ObjectRecord<String, EmailRequest>> listenerContainer =
                StreamMessageListenerContainer.create(factory, options);

        try {
            factory.getConnection().streamCommands()
                   .xGroupCreate(STREAM_KEY.getBytes(), CONSUMER_GROUP, ReadOffset.from("0-0"), true);
        } catch (Exception e) {
            // Grupo já existe, segue o jogo
        }

        Subscription subscription = listenerContainer.receive(
                Consumer.from(CONSUMER_GROUP, "instance-1"),
                StreamOffset.create(STREAM_KEY, ReadOffset.lastConsumed()),
                streamListener
        );

        listenerContainer.start();
        return subscription;
    }
}