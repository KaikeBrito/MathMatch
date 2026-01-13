package com.example.mathmatch.modules.payment.gateway.mock;

import com.example.mathmatch.modules.payment.dto.BankAccountDTO;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.gateway.GatewayResponse;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public String createRecipientAccount(TutorProfile tutor, BankAccountDTO bankData) {
        log.info("🏦 [GATEWAY] Criando Sub-conta para Tutor: {}", tutor.getUser().getName());
        return "acct_" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Override
    public GatewayResponse createTransaction(Payment payment, String recipientId, int netAmount, int platformFee) {
        log.info("🏦 [GATEWAY] Iniciando Transação com SPLIT DE PAGAMENTO");
        log.info("   ↳ Valor Total: R$ {}", payment.getGrossAmountCents() / 100.0);
        
        double platformAmount = platformFee / 100.0;
        double tutorAmount = netAmount / 100.0;

        log.info("   ⚡ SPLIT RULE 1 (Plataforma): R$ {} (Liable: true)", platformAmount);
        log.info("   ⚡ SPLIT RULE 2 (Recebedor {}): R$ {} (Liable: false)", recipientId, tutorAmount);
        
        String fakeExternalId = "tx_split_" + UUID.randomUUID().toString().substring(0, 8);

        return GatewayResponse.builder()
                .externalId(fakeExternalId)
                .paymentUrl("https://gateway.mock.com/checkout/" + fakeExternalId)
                .qrCodePayload("00020126360014...")
                .build();
    }

    @Override
    public void transferFunds(String recipientId, Integer amountCents) {
        log.info("🏦 [GATEWAY] Processando Payout (Saque)");
        log.info("   ↳ De: Sub-conta {}", recipientId);
        log.info("   ↳ Valor: R$ {}", amountCents / 100.0);
    }

    @Override
    public PaymentStatus getPaymentStatus(String externalReference) {
        return PaymentStatus.APPROVED;
    }
}