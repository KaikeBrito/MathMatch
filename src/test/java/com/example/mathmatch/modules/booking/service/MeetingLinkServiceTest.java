package com.example.mathmatch.modules.booking.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;

class MeetingLinkServiceTest {

    private final MeetingLinkService service = new MeetingLinkService();

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(service, "baseUrl", "https://meet.jit.si/mathmatch-v1-"); 
    }
    
    @Test
    @DisplayName("Deve gerar um link válido do Jitsi com prefixo correto")
    void shouldGenerateValidLink() {
        String link = service.generateMeetingLink();
        
        System.out.println("Link gerado: " + link); 

        assertNotNull(link);
        assertTrue(link.startsWith("https://meet.jit.si/mathmatch-v1-"), 
            "O link deveria começar com o prefixo correto. Valor recebido: " + link);
    }

    @Test
    @DisplayName("Deve gerar links únicos a cada chamada (Colisão Zero)")
    void shouldGenerateUniqueLinks() {
        String link1 = service.generateMeetingLink();
        String link2 = service.generateMeetingLink();

        assertNotEquals(link1, link2, "Os links gerados não podem ser iguais");
    }
}