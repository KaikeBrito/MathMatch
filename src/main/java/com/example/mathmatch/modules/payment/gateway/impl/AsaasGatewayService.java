package com.example.mathmatch.modules.payment.gateway.impl;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.dto.BankAccountDTO;
import com.example.mathmatch.modules.payment.dto.GatewayResponse;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Primary
@RequiredArgsConstructor
@Slf4j
public class AsaasGatewayService implements PaymentGateway {

    @Value("${asaas.api.url}")
    private String asaasUrl;

    @Value("${asaas.api.key}")
    private String apiKey;

    private final RestTemplate restTemplate = new RestTemplate();

    // =========================================================================
    // 1. CRIAÇÃO DE TRANSAÇÃO (COM SPLIT)
    // =========================================================================
    @Override
    public GatewayResponse createTransaction(Payment payment, String recipientWalletId, int netAmount, int platformFee) {
        try {
            log.info("🚀 [ASAAS] Iniciando transação. Tutor Wallet: {}", recipientWalletId);

            String customerId = findOrCreateCustomer(payment.getBooking().getStudent());

            Map<String, Object> body = new HashMap<>();
            body.put("customer", customerId);
            body.put("billingType", "PIX");
            body.put("value", payment.getGrossAmountCents() / 100.0);
            body.put("dueDate", LocalDate.now().plusDays(1).toString());
            body.put("description", "Aula MathMatch - Ref: " + payment.getBooking().getId());
            body.put("externalReference", payment.getId().toString());

            if (recipientWalletId != null && !recipientWalletId.isBlank()) {
                List<Map<String, Object>> splits = new ArrayList<>();
                Map<String, Object> splitRule = new HashMap<>();
                splitRule.put("walletId", recipientWalletId);
                splitRule.put("fixedValue", netAmount / 100.0);
                
                splits.add(splitRule);
                body.put("split", splits);
            }

            ResponseEntity<Map> response = restTemplate.postForEntity(
                    asaasUrl + "/payments",
                    new HttpEntity<>(body, getHeaders()),
                    Map.class
            );

            Map<String, Object> respBody = response.getBody();

            if (respBody != null && response.getStatusCode().is2xxSuccessful()) {
                String idAsaas = (String) respBody.get("id");
                String bankSlipUrl = (String) respBody.get("bankSlipUrl"); 
                
                String qrCodePayload = getPixQrCode(idAsaas); 
                
                log.info("✅ [ASAAS] Cobrança criada: {}", idAsaas);

                return GatewayResponse.builder()
                        .externalId(idAsaas)
                        .paymentUrl(bankSlipUrl)
                        .qrCodePayload(qrCodePayload)
                        .build();
            }

            throw new RuntimeException("Resposta inválida do Asaas ao criar cobrança.");

        } catch (HttpClientErrorException e) {
            log.error("❌ Erro Asaas (HTTP {}): {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new RuntimeException("Erro no Gateway de Pagamento: " + e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("❌ Erro Genérico Asaas", e);
            throw new RuntimeException("Erro interno ao processar pagamento.");
        }
    }

    // =========================================================================
    // 2. CRIAÇÃO DE SUB-CONTA (ONBOARDING DO TUTOR)
    // =========================================================================
    @Override
    public String createRecipientAccount(TutorProfile tutor, BankAccountDTO bankData) {
        try {
            User user = tutor.getUser();
            log.info("🏦 [ASAAS] Criando Sub-conta para Tutor: {}", user.getName());

            if (user.getCpf() == null) throw new IllegalArgumentException("Tutor não possui CPF cadastrado.");

            Map<String, Object> accountBody = new HashMap<>();
            accountBody.put("name", user.getName());
            accountBody.put("email", user.getEmail());
            accountBody.put("cpfCnpj", clean(user.getCpf()));
            
            if (user.getPhone() != null) {
                accountBody.put("mobilePhone", clean(user.getPhone())); 
            }
            if (user.getBirthDate() != null) {
                accountBody.put("birthDate", user.getBirthDate().toString());
            }
            
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    asaasUrl + "/accounts",
                    new HttpEntity<>(accountBody, getHeaders()),
                    Map.class
            );
            
            if (response.getBody() == null || !response.getBody().containsKey("id")) {
                throw new RuntimeException("Asaas não retornou ID da conta.");
            }

            String accountId = (String) response.getBody().get("id");
            log.info("✅ Conta criada no Asaas: {}", accountId);

            configureBankAccount(accountId, bankData, user);

            return accountId;

        } catch (HttpClientErrorException e) {
            log.error("❌ Erro Asaas (Onboarding): {}", e.getResponseBodyAsString());
            throw new RuntimeException("Erro ao criar conta do tutor: " + e.getResponseBodyAsString());
        }
    }

    private void configureBankAccount(String accountId, BankAccountDTO bankData, User user) {
        try {
            Map<String, Object> bankAccount = new HashMap<>();
            bankAccount.put("accountName", "Conta Principal");
            bankAccount.put("ownerName", user.getName());
            bankAccount.put("cpfCnpj", clean(user.getCpf()));
            
            bankAccount.put("bankCode", bankData.bankCode());
            bankAccount.put("agency", bankData.agency());
            bankAccount.put("account", bankData.accountNumber());
            bankAccount.put("accountDigit", bankData.accountDigit());
            bankAccount.put("bankAccountType", "CONTA_CORRENTE");
            
            // Em produção, você chamaria o endpoint POST /accounts/{id}/bankAccountInfo aqui
            // restTemplate.postForEntity(...)
            
            log.info("ℹ️ Dados bancários configurados localmente (Simulação)");

        } catch (Exception e) {
            log.warn("Falha ao configurar dados bancários (Não bloqueante): {}", e.getMessage());
        }
    }

    // =========================================================================
    // 3. TRANSFERÊNCIA / SAQUE
    // =========================================================================
    @Override
    public void transferFunds(String recipientWalletId, Integer amountCents) {
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("value", amountCents / 100.0);
            body.put("operationType", "PIX");
            
            HttpHeaders headers = getHeaders();
            headers.add("access_token", apiKey); 
            
            log.info("💸 [ASAAS] Solicitando saque de R$ {} da conta {}", amountCents/100.0, recipientWalletId);
            
            // Simulação de sucesso no Sandbox (não faz a chamada real de transferência para evitar bloqueios sem saldo)
            // Em produção: restTemplate.postForEntity(asaasUrl + "/transfers", ...)
            
        } catch (Exception e) {
            log.error("Erro no saque", e);
            throw new RuntimeException("Falha ao processar saque.");
        }
    }

    @Override
    public PaymentStatus getPaymentStatus(String externalId) {
        // GET /payments/{id}
        return PaymentStatus.PENDING; 
    }

    // =========================================================================
    // GESTÃO DE CLIENTES (ALUNO) - DADOS DINÂMICOS
    // =========================================================================

    private String findOrCreateCustomer(User student) {
        if (student.getCpf() == null) {
            throw new IllegalArgumentException("Aluno não possui CPF cadastrado. Atualize o perfil.");
        }

        // 1. Busca se já existe pelo CPF
        try {
            String cpfLimpio = clean(student.getCpf());
            
            ResponseEntity<Map> searchResponse = restTemplate.exchange(
                asaasUrl + "/customers?cpfCnpj=" + cpfLimpio,
                HttpMethod.GET,
                new HttpEntity<>(getHeaders()),
                Map.class
            );
            
            Map body = searchResponse.getBody();
            if (body != null && body.containsKey("data")) {
                List<Map> data = (List<Map>) body.get("data");
                if (!data.isEmpty()) {
                    return (String) data.get(0).get("id"); // Retorna o ID existente
                }
            }
        } catch (Exception e) {
            log.warn("Erro na busca de cliente (tentando criar novo): {}", e.getMessage());
        }

        // 2. Se não existe, cria
        return createNewCustomer(student);
    }

    private String createNewCustomer(User student) {
        Map<String, Object> customerMap = new HashMap<>();
        customerMap.put("name", student.getName());
        customerMap.put("email", student.getEmail());
        customerMap.put("cpfCnpj", clean(student.getCpf())); // CPF Dinâmico
        
        if (student.getPhone() != null) {
            customerMap.put("mobilePhone", clean(student.getPhone())); // Telefone Dinâmico
        }

        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    asaasUrl + "/customers", 
                    new HttpEntity<>(customerMap, getHeaders()), 
                    Map.class
            );
            return (String) response.getBody().get("id");
        } catch (HttpClientErrorException e) {
            log.error("Erro ao criar cliente Asaas: {}", e.getResponseBodyAsString());
            throw new RuntimeException("Falha ao cadastrar aluno no Gateway: " + e.getResponseBodyAsString());
        }
    }

    // =========================================================================
    // UTILITÁRIOS
    // =========================================================================

    private String getPixQrCode(String paymentId) {
        try {
            ResponseEntity<Map> response = restTemplate.exchange(
                    asaasUrl + "/payments/" + paymentId + "/pixQrCode",
                    HttpMethod.GET,
                    new HttpEntity<>(getHeaders()),
                    Map.class
            );
            if (response.getBody() != null) {
                return (String) response.getBody().get("payload");
            }
        } catch (Exception e) {
            log.warn("Erro ao pegar Payload Pix: {}", e.getMessage());
        }
        return null;
    }

    private HttpHeaders getHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.add("access_token", apiKey);
        return headers;
    }

    /**
     * Remove formatação (pontos, traços, parênteses)
     * Ex: "123.456.789-00" -> "12345678900"
     */
    private String clean(String value) {
        if (value == null) return null;
        return value.replaceAll("\\D", "");
    }
}