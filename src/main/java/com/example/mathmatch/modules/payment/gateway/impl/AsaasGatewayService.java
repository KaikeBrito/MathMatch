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
            log.info("🏦 [ASAAS] Iniciando Onboarding Real para: {}", user.getName());

            // 1. Validação Prévia (Fail Fast Strategy)
            validateKycData(user);

            Map<String, Object> accountBody = new HashMap<>();
            accountBody.put("name", user.getName());
            accountBody.put("email", user.getEmail());
            accountBody.put("cpfCnpj", clean(user.getCpf()));
            accountBody.put("mobilePhone", clean(user.getPhone()));
            accountBody.put("birthDate", user.getBirthDate().toString());

            // 2. Endereço Dinâmico (Vem do Banco)
            accountBody.put("postalCode", clean(user.getPostalCode()));
            accountBody.put("address", user.getAddress());
            accountBody.put("addressNumber", user.getAddressNumber());
            accountBody.put("province", user.getProvince()); // Bairro
            if (user.getComplement() != null) {
                accountBody.put("complement", user.getComplement());
            }

            // 3. Renda Dinâmica (Baseada na precificação do Tutor)
            // Lógica: Se o tutor cobra R$ 50/hora, em 160h (mês cheio) ele ganharia R$ 8.000
            // Se ele não definiu preço ainda, assumimos um piso de R$ 2.000 para não falhar
            double hourlyRate = (tutor.getHourlyRateCents() != null) ? tutor.getHourlyRateCents() / 100.0 : 0.0;
            double incomeEstimation = (hourlyRate > 0) ? hourlyRate * 160 : 2500.00;
            
            accountBody.put("incomeValue", incomeEstimation);

            // Chamada à API
            ResponseEntity<Map> response = restTemplate.postForEntity(
                    asaasUrl + "/accounts",
                    new HttpEntity<>(accountBody, getHeaders()),
                    Map.class
            );
            
            Map<String, Object> respBody = response.getBody();

            if (respBody == null || !respBody.containsKey("id")) {
                throw new RuntimeException("Resposta inválida do Asaas: ID não retornado.");
            }

            String accountId = (String) respBody.get("id"); 
            String walletId = (String) respBody.get("walletId"); 

            String idParaSalvarNoBanco = (walletId != null && !walletId.isBlank()) ? walletId : accountId;

            log.info("✅ Conta criada. Subconta ID: {} | Wallet ID: {} | ID Salvo: {}", 
                    accountId, walletId, idParaSalvarNoBanco);
            // ---------------------------------------------

            configureBankAccount(accountId, bankData, user);

            return idParaSalvarNoBanco;

        } catch (HttpClientErrorException e) {
            log.error("❌ Erro Asaas (Onboarding): {}", e.getResponseBodyAsString());
            // Repassa o erro detalhado do Asaas para facilitar o debug
            throw new RuntimeException("Erro Asaas: " + extractErrorMessage(e)); 
        }
    }
    

	/**
     * Valida se o usuário tem todos os dados obrigatórios ANTES de chamar a API.
     * Isso evita chamadas inúteis e erros 400 genéricos.
     */
    private void validateKycData(User user) {
        List<String> missingFields = new ArrayList<>();

        if (user.getCpf() == null) missingFields.add("CPF");
        if (user.getPhone() == null) missingFields.add("Celular");
        if (user.getBirthDate() == null) missingFields.add("Data de Nascimento");
        if (user.getPostalCode() == null) missingFields.add("CEP");
        if (user.getAddress() == null) missingFields.add("Endereço (Rua)");
        if (user.getAddressNumber() == null) missingFields.add("Número do Endereço");
        if (user.getProvince() == null) missingFields.add("Bairro");

        if (!missingFields.isEmpty()) {
            String msg = "Dados cadastrais incompletos para criar carteira: " + String.join(", ", missingFields);
            log.warn("⛔ Bloqueio de Onboarding: {}", msg);
            throw new IllegalArgumentException(msg);
        }
    }

    private void configureBankAccount(String accountId, BankAccountDTO bankData, User user) {
        try {
            Map<String, Object> bankBody = new HashMap<>();
            bankBody.put("accountName", "Conta Principal");
            
            bankBody.put("ownerName", user.getName());
            bankBody.put("cpfCnpj", clean(user.getCpf()));
            
            bankBody.put("bankCode", bankData.bankCode());
            bankBody.put("agency", bankData.agency());
            bankBody.put("account", bankData.accountNumber());
            bankBody.put("accountDigit", bankData.accountDigit());
            bankBody.put("bankAccountType", "CONTA_CORRENTE");
            
               restTemplate.postForEntity(
                   asaasUrl + "/accounts/" + accountId + "/bankAccountInfo",
                   new HttpEntity<>(bankBody, getHeaders()),
                   Map.class
               );
         
            
            log.info("ℹ️ Dados bancários vinculados internamente.");

        } catch (Exception e) {
            log.warn("Falha ao configurar dados bancários na API (Não bloqueante): {}", e.getMessage());
        }
    }

    private String extractErrorMessage(HttpClientErrorException e) {
        return e.getResponseBodyAsString(); 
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
            // headers.add("walletId", recipientWalletId); // Header alternativo se a chave Mestre permitir
            
            log.info("💸 [ASAAS] Solicitando saque de R$ {} da conta {}", amountCents/100.0, recipientWalletId);
                        
        } catch (Exception e) {
            log.error("Erro no saque", e);
            throw new RuntimeException("Falha ao processar saque.");
        }
    }

    @Override
    public PaymentStatus getPaymentStatus(String externalId) {
        return PaymentStatus.PENDING; 
    }

    // =========================================================================
    // GESTÃO DE CLIENTES (ALUNO) - DADOS DINÂMICOS
    // =========================================================================

    private String findOrCreateCustomer(User student) {
        if (student.getCpf() == null) {
            throw new IllegalArgumentException("Aluno não possui CPF cadastrado.");
        }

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
                    return (String) data.get(0).get("id");
                }
            }
        } catch (Exception e) {
            log.warn("Erro na busca de cliente, criando novo...");
        }

        return createNewCustomer(student);
    }

    private String createNewCustomer(User student) {
        Map<String, Object> customerMap = new HashMap<>();
        customerMap.put("name", student.getName());
        customerMap.put("email", student.getEmail());
        customerMap.put("cpfCnpj", clean(student.getCpf()));
        
        if (student.getPhone() != null) {
            customerMap.put("mobilePhone", clean(student.getPhone()));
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
            throw new RuntimeException("Falha ao cadastrar aluno: " + e.getResponseBodyAsString());
        }
    }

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
        headers.add("User-Agent", "MathMatch-App");
        return headers;
    }

    private String clean(String value) {
        if (value == null) return null;
        return value.replaceAll("\\D", "");
    }
}