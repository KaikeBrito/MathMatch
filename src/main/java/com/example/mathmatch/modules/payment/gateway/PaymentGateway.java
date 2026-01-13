package com.example.mathmatch.modules.payment.gateway;

import com.example.mathmatch.modules.payment.dto.BankAccountDTO;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

public interface PaymentGateway {

    // Cria a transação (Agora suportando Split internamente)
	GatewayResponse createTransaction(Payment payment, String recipientId, int netAmount, int platformFee);
	
    // Cria uma "Sub-conta" ou "Recebedor" no Gateway
    // Retorna o ID da conta criada (ex: "acct_user_001")
    String createRecipientAccount(TutorProfile tutor, BankAccountDTO bankData);

    // Verifica o saldo real no Gateway (Opcional, mas bom para auditoria)
    PaymentStatus getPaymentStatus(String externalReference);

    // Realiza o Saque da Sub-conta para o Banco externo
    void transferFunds(String recipientId, Integer amountCents);
    
}