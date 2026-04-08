package com.example.mathmatch.config.properties;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "asaas.api")
@Validated
@Getter
@Setter
public class AsaasProperties {

    @NotBlank
    private String url;

    @NotBlank
    private String key;
}
