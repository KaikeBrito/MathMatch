package com.example.mathmatch.modules.payment.gateway;

import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.PaymentStatus;

public interface PaymentGateway {
    
    /**
     * Envia os dados para o banco/gateway e retorna o payload de resposta.
     * @param payment O pagamento interno que criamos.
     * @return Um objeto contendo o ID externo e o Link/QR Code de pagamento.
     */
    GatewayResponse createTransaction(Payment payment);
    
    PaymentStatus getPaymentStatus(String externalReference);
}