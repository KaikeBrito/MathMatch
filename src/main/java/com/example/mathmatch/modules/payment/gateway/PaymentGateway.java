package com.example.mathmatch.modules.payment.gateway;

import com.example.mathmatch.modules.payment.dto.BankAccountDTO;
import com.example.mathmatch.modules.payment.dto.GatewayResponse;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

public interface PaymentGateway {

    /**
     * Cria a cobrança no Gateway.
     * @param payment Dados do pagamento e valores.
     * @param recipientWalletId ID da conta do tutor no Asaas (para o Split).
     * @param netAmount Valor líquido que vai para o tutor.
     * @param platformFee Valor que fica para a plataforma.
     */
    GatewayResponse createTransaction(Payment payment, String recipientWalletId, int netAmount, int platformFee);

    /**
     * Cria uma sub-conta (Wallet) para o Tutor no Asaas.
     * Retorna o ID da conta (ex: acct_12345).
     */
    String createRecipientAccount(TutorProfile tutor, BankAccountDTO bankData);

    /**
     * Transfere valores da sub-conta do Asaas para o banco externo do Tutor (Saque/Pix).
     */
    void transferFunds(String recipientWalletId, Integer amountCents);

    /**
     * Consulta status real.
     */
    PaymentStatus getPaymentStatus(String externalReference);
}