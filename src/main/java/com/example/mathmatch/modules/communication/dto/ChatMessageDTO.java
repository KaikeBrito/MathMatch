package com.example.mathmatch.modules.communication.dto;

import lombok.Builder;
import java.util.UUID;

@Builder
public record ChatMessageDTO(
    UUID senderId,
    UUID recipientId,
    String content
) {}