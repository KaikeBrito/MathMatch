package com.example.mathmatch.modules.payment.gateway;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class GatewayResponse {
    private String externalId;
    private String paymentUrl; 
    private String qrCodePayload;
}
