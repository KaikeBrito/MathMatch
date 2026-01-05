package com.example.mathmatch.modules.payment.gateway;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GatewayResponse {
    private String externalId;
    private String paymentUrl; 
    private String qrCodePayload;
}
