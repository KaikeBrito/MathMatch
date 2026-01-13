package com.example.mathmatch.modules.booking.service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
@Slf4j
public class MeetingLinkService {

    @Value("${application.meeting.provider-url}")
    private String baseUrl;
    
    @Value("${application.meeting.room-prefix}")
    private String appPrefix;

    @PostConstruct
    public void init() {
        log.info("🎥 Meeting Service configurado. Provider: {}", baseUrl);
    }

    public String generateMeetingLink() {
        String uniqueRoomId = UUID.randomUUID().toString();
        return baseUrl + (baseUrl.endsWith("/") ? "" : "/") + appPrefix + "-" + uniqueRoomId;
    }
}