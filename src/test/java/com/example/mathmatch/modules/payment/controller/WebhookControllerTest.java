package com.example.mathmatch.modules.payment.controller;

import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.service.PaymentService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebhookControllerTest {

    @Mock
    private PaymentService paymentService;

    // Usamos um ObjectMapper real para testar a leitura da árvore JSON do Controller
    private final ObjectMapper objectMapper = new ObjectMapper();

    private WebhookController webhookController;

    @BeforeEach
    void setUp() {
        webhookController = new WebhookController(paymentService, objectMapper);
    }

    @Test
    @DisplayName("Deve processar Webhook válido com estrutura plana (data)")
    void shouldProcessValidWebhookWithFlatData() {
        // Simula o JSON enviado pelo Asaas (estrutura simples)
        String payload = """
            {
                "id": "evt_123",
                "type": "PAYMENT_CREATED",
                "data": {
                    "id": "ext_456",
                    "status": "PENDING",
                    "account_id": "acc_789"
                }
            }
            """;
        String signature = "valid_signature";

        ResponseEntity<Void> response = webhookController.handlePaymentWebhook(null, signature, payload);

        // Captura o evento montado pelo controller para verificarmos se os campos foram extraídos corretamente
        ArgumentCaptor<WebhookEvent> eventCaptor = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(paymentService, times(1)).processWebhook(eventCaptor.capture(), isNull(), eq(signature), eq(payload));

        WebhookEvent event = eventCaptor.getValue();
        assertEquals("evt_123", event.id());
        assertEquals("PAYMENT_CREATED", event.eventType());
        assertEquals("ext_456", event.externalId());
        assertEquals("acc_789", event.accountId());
        assertEquals("PENDING", event.payloadStatus());
        
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    @DisplayName("Deve processar Webhook válido com estrutura aninhada (data.object)")
    void shouldProcessValidWebhookWithNestedObject() {
        // Simula o JSON onde os dados ficam dentro de 'data.object' e 'account' fica na raiz
        String payload = """
            {
                "type": "PAYMENT_UPDATED",
                "account": "acc_111",
                "data": {
                    "object": {
                        "id": "ext_999",
                        "status": "RECEIVED"
                    }
                }
            }
            """;

        ResponseEntity<Void> response = webhookController.handlePaymentWebhook(null, null, payload);

        ArgumentCaptor<WebhookEvent> eventCaptor = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(paymentService, times(1)).processWebhook(eventCaptor.capture(), isNull(), isNull(), eq(payload));

        WebhookEvent event = eventCaptor.getValue();
        assertEquals("PAYMENT_UPDATED", event.eventType());
        assertEquals("ext_999", event.externalId());
        assertEquals("acc_111", event.accountId());
        assertEquals("RECEIVED", event.payloadStatus());

        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    @DisplayName("Deve ignorar Webhook incompleto (Sem externalReference)")
    void shouldIgnoreIncompleteWebhook() {
        // Simula um JSON sem o ID externo de referência
        String payload = """
            {
                "type": "PAYMENT_CREATED",
                "data": {
                    "status": "PENDING"
                }
            }
            """;

        ResponseEntity<Void> response = webhookController.handlePaymentWebhook(null, "sig", payload);

        // Verifica se ignorou e NÃO chamou o serviço
        verify(paymentService, never()).processWebhook(any(), any(), any(), any());
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    @DisplayName("Deve ignorar Webhook com type UNKNOWN e testar tratamento de nulos no getText")
    void shouldIgnoreUnknownWebhookAndTestNullChecks() {
        // Passando campos explicitamente nulos para cobrir a condição node.get(fieldName).isNull()
        String payload = """
            {
                "id": null,
                "data": {
                    "id": null
                }
            }
            """;

        ResponseEntity<Void> response = webhookController.handlePaymentWebhook(null, "sig", payload);

        verify(paymentService, never()).processWebhook(any(), any(), any(), any());
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    @DisplayName("Deve repassar asaas-access-token ao serviço")
    void shouldForwardAccessTokenHeader() {
        String payload = """
            {
                "id": "evt_tok",
                "type": "PAYMENT_CREATED",
                "data": { "id": "ext_x", "status": "PENDING" }
            }
            """;

        webhookController.handlePaymentWebhook("my-access-token", null, payload);

        ArgumentCaptor<WebhookEvent> eventCaptor = ArgumentCaptor.forClass(WebhookEvent.class);
        verify(paymentService, times(1)).processWebhook(
                eventCaptor.capture(), eq("my-access-token"), isNull(), eq(payload));
        assertEquals("evt_tok", eventCaptor.getValue().id());
    }

    @Test
    @DisplayName("Deve retornar Bad Request ao receber JSON inválido (Exception Catch)")
    void shouldReturnBadRequestOnInvalidJson() {
        // Envia um JSON quebrado para forçar a exceção no objectMapper.readTree
        String badPayload = "isso_nao_e_json";

        ResponseEntity<Void> response = webhookController.handlePaymentWebhook(null, "sig", badPayload);

        // O erro é pego pelo catch e retorna 400 Bad Request
        verify(paymentService, never()).processWebhook(any(), any(), any(), any());
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }
}