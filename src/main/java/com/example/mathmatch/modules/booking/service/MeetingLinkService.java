package com.example.mathmatch.modules.booking.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.util.UUID;

@Service
public class MeetingLinkService {

    @Value("${application.meeting.provider-url}")
    private String baseUrl;
    
    @Value("${application.meeting.room-prefix}")
    private String appPrefix;

    /**
     * Gera uma URL única.
     */
    public String generateMeetingLink() {
        String uniqueRoomId = UUID.randomUUID().toString();
        return baseUrl + appPrefix + uniqueRoomId;
    }
}