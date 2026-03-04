package com.example.mathmatch.modules.payment.exceptions;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PaymentGatewayExceptionTest {

    @Test
    @DisplayName("Deve instanciar exceção apenas com a mensagem de erro")
    void shouldCreateExceptionWithMessageOnly() {
        String errorMessage = "Falha na comunicação com o Asaas";
        
        PaymentGatewayException exception = new PaymentGatewayException(errorMessage);

        assertNotNull(exception);
        assertEquals(errorMessage, exception.getMessage());
    }

    @Test
    @DisplayName("Deve instanciar exceção com mensagem e a causa raiz (Throwable)")
    void shouldCreateExceptionWithMessageAndCause() {
        String errorMessage = "Erro interno ao processar pagamento";
        Throwable rootCause = new RuntimeException("Timeout na conexão");
        
        PaymentGatewayException exception = new PaymentGatewayException(errorMessage, rootCause);

        assertNotNull(exception);
        assertEquals(errorMessage, exception.getMessage());
        assertEquals(rootCause, exception.getCause());
    }
}