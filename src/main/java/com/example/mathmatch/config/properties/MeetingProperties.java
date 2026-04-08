package com.example.mathmatch.config.properties;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "application.meeting")
@Validated
@Getter
@Setter
public class MeetingProperties {

    @NotBlank
    private String providerUrl;

    @NotBlank
    private String roomPrefix;

    private LiveKit livekit = new LiveKit();

    @Getter
    @Setter
    public static class LiveKit {

        @NotBlank
        private String url;

        @NotBlank
        private String apiKey;

        @NotBlank
        private String apiSecret;
    }
}
