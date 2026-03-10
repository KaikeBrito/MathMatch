package com.example.mathmatch.modules.booking.dto;

import lombok.Builder;

@Builder
public record VideoRoomCredentialsDTO(
        String wsUrl,       // A URL do servidor WebRTC (wss://livekit.seudominio.com)
        String roomName,    // O ID da sala
        String token        // O JWT blindado para o LiveKit
) {}