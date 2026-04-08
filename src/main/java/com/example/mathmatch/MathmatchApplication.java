package com.example.mathmatch;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.example.mathmatch.config.properties.AsaasProperties;
import com.example.mathmatch.config.properties.JwtProperties;
import com.example.mathmatch.config.properties.MeetingProperties;
import com.example.mathmatch.config.properties.PaymentProperties;

@SpringBootApplication
@EnableScheduling
@EnableCaching
@EnableConfigurationProperties({JwtProperties.class, PaymentProperties.class, AsaasProperties.class, MeetingProperties.class})
public class MathmatchApplication {

	public static void main(String[] args) {
		SpringApplication.run(MathmatchApplication.class, args);
	}

}
