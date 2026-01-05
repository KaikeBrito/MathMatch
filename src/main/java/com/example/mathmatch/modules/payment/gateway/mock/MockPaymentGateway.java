package com.example.mathmatch.modules.payment.gateway.mock;

import com.example.mathmatch.modules.payment.gateway.GatewayResponse;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.PaymentStatus;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component 
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public GatewayResponse createTransaction(Payment payment) {
        log.info("🏦 [MOCK BANK] Processando pagamento de R$ {}...", payment.getGrossAmountCents() / 100.0);
        
        try { Thread.sleep(300); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }

        String fakeExternalId = "mock_tx_" + UUID.randomUUID().toString().substring(0, 8);
        
        return GatewayResponse.builder()
                .externalId(fakeExternalId)
                .paymentUrl("https://mathmatch.com/checkout-simulado/" + fakeExternalId)
                .qrCodePayload(payment.getMethod().name().equals("PIX") ? "00020126360014BR.GOV.BCB.PIX..." : null)
                .build();
    }
    
    @Override
    public PaymentStatus getPaymentStatus(String externalReference) {
        log.info("🏦 [MOCK BANK] Verificando status manual para: {}", externalReference);
        return PaymentStatus.APPROVED;
    }
}
