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
import org.springframework.core.ParameterizedTypeReference;

import com.example.mathmatch.config.properties.AsaasProperties;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.dto.BankAccountDTO;
import com.example.mathmatch.modules.payment.dto.GatewayResponse;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.payment.exceptions.PaymentGatewayException; 

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@Primary
@RequiredArgsConstructor
@Slf4j
public class AsaasGatewayService implements PaymentGateway {

    private final AsaasProperties asaasProperties;
    private final RestTemplate asaasRestTemplate;

    private static final String FIELD_CPF_CNPJ = "cpfCnpj";
    private static final String FIELD_ID = "id";
    private static final String FIELD_NAME = "name";
    private static final String FIELD_EMAIL = "email";
    private static final String FIELD_MOBILE_PHONE = "mobilePhone";

    private final ParameterizedTypeReference<Map<String, Object>> mapTypeReference = new ParameterizedTypeReference<Map<String, Object>>() {};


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

            ResponseEntity<Map<String, Object>> response = asaasRestTemplate.exchange(
                    asaasProperties.getUrl() + "/payments",
                    HttpMethod.POST,
                    new HttpEntity<>(body, getHeaders()),
                    mapTypeReference
            );

            Map<String, Object> respBody = response.getBody();

            if (respBody != null && response.getStatusCode().is2xxSuccessful()) {
                String idAsaas = (String) respBody.get(FIELD_ID);
                String bankSlipUrl = (String) respBody.get("bankSlipUrl"); 
                String qrCodePayload = getPixQrCode(idAsaas); 
                
                log.info("✅ [ASAAS] Cobrança criada: {}", idAsaas);

                return GatewayResponse.builder()
                        .externalId(idAsaas)
                        .paymentUrl(bankSlipUrl)
                        .qrCodePayload(qrCodePayload)
                        .build();
            }

            throw new PaymentGatewayException("Resposta inválida do Asaas ao criar cobrança.");

        } catch (HttpClientErrorException e) {
            log.error("❌ Erro Asaas (HTTP {}): {}", e.getStatusCode(), e.getResponseBodyAsString());
            throw new PaymentGatewayException("Erro no Gateway de Pagamento: " + e.getResponseBodyAsString());
        } catch (Exception e) {
            log.error("❌ Erro Genérico Asaas", e);
            throw new PaymentGatewayException("Erro interno ao processar pagamento.", e);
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

            validateKycData(user);

            Map<String, Object> accountBody = new HashMap<>();
            accountBody.put(FIELD_NAME, user.getName());
            accountBody.put(FIELD_EMAIL, user.getEmail());
            accountBody.put(FIELD_CPF_CNPJ, clean(user.getCpf()));
            accountBody.put(FIELD_MOBILE_PHONE, clean(user.getPhone()));
            accountBody.put("birthDate", user.getBirthDate().toString());

            accountBody.put("postalCode", clean(user.getPostalCode()));
            accountBody.put("address", user.getAddress());
            accountBody.put("addressNumber", user.getAddressNumber());
            accountBody.put("province", user.getProvince()); 
            if (user.getComplement() != null) {
                accountBody.put("complement", user.getComplement());
            }

            double hourlyRate = (tutor.getHourlyRateCents() != null) ? tutor.getHourlyRateCents() / 100.0 : 0.0;
            double incomeEstimation = (hourlyRate > 0) ? hourlyRate * 160 : 2500.00;
            
            accountBody.put("incomeValue", incomeEstimation);

            ResponseEntity<Map<String, Object>> response = asaasRestTemplate.exchange(
                    asaasProperties.getUrl() + "/accounts",
                    HttpMethod.POST,
                    new HttpEntity<>(accountBody, getHeaders()),
                    mapTypeReference
            );
            
            Map<String, Object> respBody = response.getBody();

            if (respBody == null || !respBody.containsKey(FIELD_ID)) {
                throw new PaymentGatewayException("Resposta inválida do Asaas: ID não retornado.");
            }

            String accountId = (String) respBody.get(FIELD_ID); 
            String walletId = (String) respBody.get("walletId"); 

            String idParaSalvarNoBanco = (walletId != null && !walletId.isBlank()) ? walletId : accountId;

            log.info("✅ Conta criada. Subconta ID: {} | Wallet ID: {} | ID Salvo: {}", 
                    accountId, walletId, idParaSalvarNoBanco);

            configureBankAccount(accountId, bankData, user);

            return idParaSalvarNoBanco;

        } catch (HttpClientErrorException e) {
            log.error("❌ Erro Asaas (Onboarding): {}", e.getResponseBodyAsString());
            throw new PaymentGatewayException("Erro Asaas: " + extractErrorMessage(e)); 
        }
    }
    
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
            bankBody.put(FIELD_CPF_CNPJ, clean(user.getCpf()));
            
            bankBody.put("bankCode", bankData.bankCode());
            bankBody.put("agency", bankData.agency());
            bankBody.put("account", bankData.accountNumber());
            bankBody.put("accountDigit", bankData.accountDigit());
            bankBody.put("bankAccountType", "CONTA_CORRENTE");
            
            asaasRestTemplate.exchange(
                asaasProperties.getUrl() + "/accounts/" + accountId + "/bankAccountInfo",
                HttpMethod.POST,
                new HttpEntity<>(bankBody, getHeaders()),
                mapTypeReference
            );
         
            log.info("ℹ️ Dados bancários vinculados internamente.");

        } catch (Exception e) {
            log.warn("Falha ao configurar dados bancários na API (Não bloqueante)", e);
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
                      
            log.info("💸 [ASAAS] Solicitando saque de R$ {} da conta {}", amountCents/100.0, recipientWalletId);
                        
        } catch (Exception e) {
            log.error("Erro no saque", e);
            throw new PaymentGatewayException("Falha ao processar saque.", e);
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
            
            ResponseEntity<Map<String, Object>> searchResponse = asaasRestTemplate.exchange(
                asaasProperties.getUrl() + "/customers?" + FIELD_CPF_CNPJ + "=" + cpfLimpio,
                HttpMethod.GET,
                new HttpEntity<>(getHeaders()),
                mapTypeReference
            );
            
            Map<String, Object> body = searchResponse.getBody();
            if (body != null && body.containsKey("data")) {
                List<?> dataList = (List<?>) body.get("data");
                if (!dataList.isEmpty()) {
                    Object firstItem = dataList.get(0);
                    if(firstItem instanceof Map) {
                        return (String) ((Map<?, ?>) firstItem).get(FIELD_ID);
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Erro na busca de cliente, criando novo...", e);
        }

        return createNewCustomer(student);
    }

    private String createNewCustomer(User student) {
        Map<String, Object> customerMap = new HashMap<>();
        customerMap.put(FIELD_NAME, student.getName());
        customerMap.put(FIELD_EMAIL, student.getEmail());
        customerMap.put(FIELD_CPF_CNPJ, clean(student.getCpf()));
        
        if (student.getPhone() != null) {
            customerMap.put(FIELD_MOBILE_PHONE, clean(student.getPhone()));
        }

        try {
             ResponseEntity<Map<String, Object>> response = asaasRestTemplate.exchange(
                    asaasProperties.getUrl() + "/customers", 
                    HttpMethod.POST,
                    new HttpEntity<>(customerMap, getHeaders()), 
                    mapTypeReference
            );
            return (String) response.getBody().get(FIELD_ID);
        } catch (HttpClientErrorException e) {
            log.error("Erro ao criar cliente Asaas: {}", e.getResponseBodyAsString());
            throw new PaymentGatewayException("Falha ao cadastrar aluno: " + e.getResponseBodyAsString(), e);
        }
    }

    private String getPixQrCode(String paymentId) {
        try {
            ResponseEntity<Map<String, Object>> response = asaasRestTemplate.exchange(
                    asaasProperties.getUrl() + "/payments/" + paymentId + "/pixQrCode",
                    HttpMethod.GET,
                    new HttpEntity<>(getHeaders()),
                    mapTypeReference
            );
            if (response.getBody() != null) {
                return (String) response.getBody().get("payload");
            }
        } catch (Exception e) {
            log.warn("Erro ao pegar Payload Pix", e);
        }
        return null;
    }

    private HttpHeaders getHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.add("access_token", asaasProperties.getKey());
        headers.add("User-Agent", "MathMatch-App");
        return headers;
    }

    private String clean(String value) {
        if (value == null) return null;
        return value.replaceAll("\\D", "");
    }
}