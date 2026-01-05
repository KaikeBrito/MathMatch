package com.example.mathmatch.modules.payment.dto;

import lombok.Data;

@Data
public class WebhookEvent {
    private String externalId;
    
    private String eventType;
}