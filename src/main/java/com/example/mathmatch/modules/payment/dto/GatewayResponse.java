package com.example.mathmatch.modules.payment.dto;

import lombok.Builder;

@Builder
public record GatewayResponse(
    String externalId,
    String paymentUrl,
    String qrCodePayload
) {}