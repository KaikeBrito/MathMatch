package com.example.mathmatch.modules.booking.service;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import com.example.mathmatch.config.properties.MeetingProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class LiveKitTokenServiceTest {

    private LiveKitTokenService liveKitTokenService;

    private final String mockSecret = "my-super-secret-livekit-key-1234567890";
    private final String mockApiKey = "mock-api-key";
    private final String mockUrl = "wss://mock.livekit.cloud";

    @BeforeEach
    void setUp() {
        MeetingProperties props = new MeetingProperties();
        props.setProviderUrl("https://mock.provider");
        props.setRoomPrefix("test-");
        MeetingProperties.LiveKit lk = new MeetingProperties.LiveKit();
        lk.setUrl(mockUrl);
        lk.setApiKey(mockApiKey);
        lk.setApiSecret(mockSecret);
        props.setLivekit(lk);

        liveKitTokenService = new LiveKitTokenService(props);
        liveKitTokenService.init();
    }

    @Test
    @DisplayName("Deve gerar token JWT válido para ALUNO (sem permissão de Admin)")
    void shouldGenerateValidTokenForStudent() {
        String token = liveKitTokenService.generateRoomToken("room-123", "student-uuid", "João Aluno", false);

        assertNotNull(token);

        // Decodifica o token para verificar se as claims foram geradas corretamente
        Claims claims = Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(mockSecret.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseClaimsJws(token)
                .getBody();

        assertEquals(mockApiKey, claims.getIssuer());
        assertEquals("student-uuid", claims.getSubject());
        assertEquals("João Aluno", claims.get("name"));

        @SuppressWarnings("unchecked")
        Map<String, Object> videoGrants = (Map<String, Object>) claims.get("video");
        
        assertNotNull(videoGrants);
        assertEquals("room-123", videoGrants.get("room"));
        assertEquals(true, videoGrants.get("roomJoin"));
        assertEquals(true, videoGrants.get("canPublish"));
        assertEquals(true, videoGrants.get("canSubscribe"));
        assertNull(videoGrants.get("roomAdmin")); // Aluno não pode ser admin
    }

    @Test
    @DisplayName("Deve gerar token JWT válido para TUTOR (COM permissão de Admin)")
    void shouldGenerateValidTokenForTutor() {
        String token = liveKitTokenService.generateRoomToken("room-123", "tutor-uuid", "Maria Tutor", true);

        Claims claims = Jwts.parserBuilder()
                .setSigningKey(Keys.hmacShaKeyFor(mockSecret.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseClaimsJws(token)
                .getBody();

        @SuppressWarnings("unchecked")
        Map<String, Object> videoGrants = (Map<String, Object>) claims.get("video");
        
        assertNotNull(videoGrants);
        assertEquals(true, videoGrants.get("roomAdmin")); // Tutor DEVE ser admin
    }

    @Test
    @DisplayName("Deve retornar a URL configurada corretamente")
    void shouldReturnLiveKitUrl() {
        assertEquals(mockUrl, liveKitTokenService.getLiveKitUrl());
    }
}