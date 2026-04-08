package com.example.mathmatch.config.properties;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "application.payment")
@Validated
@Getter
@Setter
public class PaymentProperties {

    @Positive
    private double platformFeePercentage;

    @NotBlank
    private String webhookSecret;
}
