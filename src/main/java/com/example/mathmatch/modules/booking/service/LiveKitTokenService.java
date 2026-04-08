package com.example.mathmatch.modules.booking.service;

import com.example.mathmatch.config.properties.MeetingProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class LiveKitTokenService {

    private final MeetingProperties meetingProperties;

    private Key signingKey;

    @PostConstruct
    public void init() {
        this.signingKey = Keys.hmacShaKeyFor(meetingProperties.getLivekit().getApiSecret().getBytes(StandardCharsets.UTF_8));
        log.info("🎥 LiveKit Engine Configurado. URL: {}", meetingProperties.getLivekit().getUrl());
    }

    /**
     * Gera um JWT no exato padrão exigido pelo LiveKit Server.
     */
    public String generateRoomToken(String roomName, String participantIdentity, String participantName, boolean isRoomAdmin) {
        long nowMillis = System.currentTimeMillis();
        long expMillis = nowMillis + (2 * 60 * 60 * 1000);
        Date now = new Date(nowMillis);
        Date exp = new Date(expMillis);

        Map<String, Object> videoGrants = new HashMap<>();
        videoGrants.put("room", roomName);
        videoGrants.put("roomJoin", true);
        videoGrants.put("canPublish", true);
        videoGrants.put("canSubscribe", true);
        
        if (isRoomAdmin) {
            videoGrants.put("roomAdmin", true);
        }

        Map<String, Object> claims = new HashMap<>();
        claims.put("video", videoGrants);
        claims.put("name", participantName);

        return Jwts.builder()
                .setClaims(claims)
                .setIssuer(meetingProperties.getLivekit().getApiKey()) 
                .setSubject(participantIdentity) 
                .setIssuedAt(now)
                .setExpiration(exp)
                .signWith(signingKey, SignatureAlgorithm.HS256)
                .compact();
    }

    public String getLiveKitUrl() {
        return meetingProperties.getLivekit().getUrl();
    }
}