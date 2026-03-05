package com.example.mathmatch.modules.payment.gateway.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.payment.dto.BankAccountDTO;
import com.example.mathmatch.modules.payment.dto.GatewayResponse;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.exceptions.PaymentGatewayException;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

@ExtendWith(MockitoExtension.class)
class AsaasGatewayServiceTest {

    @InjectMocks
    private AsaasGatewayService asaasGatewayService;

    @Mock
    private RestTemplate restTemplate;

    private User student;
    private TutorProfile tutor;
    private Payment payment;
    private BankAccountDTO bankData;

    @BeforeEach
    void setup() {
        // Injetamos as propriedades do application.yml
        ReflectionTestUtils.setField(asaasGatewayService, "asaasUrl", "http://mock-asaas.com");
        ReflectionTestUtils.setField(asaasGatewayService, "apiKey", "mock-api-key");
        
        // Injetamos o mock do RestTemplate por cima da instância real criada com "new"
        ReflectionTestUtils.setField(asaasGatewayService, "restTemplate", restTemplate);

        // Preparamos os objetos simulados comuns a todos os testes
        student = new User();
        student.setId(UUID.randomUUID());
        student.setName("Student Test");
        student.setEmail("student@test.com");
        student.setCpf("123.456.789-00"); // CPF é obrigatório para findCustomer

        User tutorUser = new User();
        tutorUser.setId(UUID.randomUUID());
        tutorUser.setName("Tutor Test");
        tutorUser.setEmail("tutor@test.com");
        tutorUser.setCpf("098.765.432-11");
        tutorUser.setPhone("11999999999");
        tutorUser.setBirthDate(LocalDate.of(1990, 1, 1));
        tutorUser.setPostalCode("12345-678");
        tutorUser.setAddress("Rua Mock");
        tutorUser.setAddressNumber("123");
        tutorUser.setProvince("Bairro Mock");

        tutor = new TutorProfile();
        tutor.setUser(tutorUser);
        tutor.setHourlyRateCents(5000); // R$ 50,00

        Booking booking = Booking.builder()
                .id(UUID.randomUUID())
                .student(student)
                .build();

        payment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .grossAmountCents(10000) // R$ 100,00
                .build();

        bankData = new BankAccountDTO("001", "1234", "12345", "6", "123456", "1234");
    }

    @Test
    @DisplayName("Deve criar transação com split no Asaas com sucesso")
    void shouldCreateTransactionSuccessfully() {
        // Mock 1: findCustomer (GET) -> Retorna cliente existente
        ResponseEntity<Map<String, Object>> mockCustomerResponse = new ResponseEntity<>(
                Map.of("data", List.of(Map.of("id", "cus_123"))), HttpStatus.OK);
        
        when(restTemplate.exchange(
                contains("/customers"), eq(HttpMethod.GET), any(HttpEntity.class), any(ParameterizedTypeReference.class)))
                .thenReturn(mockCustomerResponse);

        // Mock 2: createPayment (POST) -> Retorna a cobrança criada
        ResponseEntity<Map<String, Object>> mockPaymentResponse = new ResponseEntity<>(
                Map.of("id", "pay_123", "bankSlipUrl", "http://slip.com"), HttpStatus.OK);
        
        when(restTemplate.exchange(
                contains("/payments"), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class)))
                .thenReturn(mockPaymentResponse);

        // Mock 3: getPixQrCode (GET) -> Retorna payload do Pix
        ResponseEntity<Map<String, Object>> mockPixResponse = new ResponseEntity<>(
                Map.of("payload", "0002012636br.gov.bcb.pix"), HttpStatus.OK);
        
        when(restTemplate.exchange(
                contains("/pixQrCode"), eq(HttpMethod.GET), any(HttpEntity.class), any(ParameterizedTypeReference.class)))
                .thenReturn(mockPixResponse);

        // Execução
        GatewayResponse response = asaasGatewayService.createTransaction(payment, "wal_123", 9000, 1000);

        // Verificações
        assertNotNull(response);
        assertEquals("pay_123", response.externalId());
        assertEquals("http://slip.com", response.paymentUrl());
        assertEquals("0002012636br.gov.bcb.pix", response.qrCodePayload());
        
        // Verifica se fez as 3 chamadas esperadas (Cliente, Pagamento, QR Code)
        verify(restTemplate, times(3)).exchange(anyString(), any(HttpMethod.class), any(HttpEntity.class), any(ParameterizedTypeReference.class));
    }

    @Test
    @DisplayName("Deve falhar ao criar transação se Asaas retornar erro HTTP")
    void shouldThrowExceptionWhenAsaasReturnsErrorOnTransaction() {
        // Mock 1: findCustomer (GET)
        ResponseEntity<Map<String, Object>> mockCustomerResponse = new ResponseEntity<>(
                Map.of("data", List.of(Map.of("id", "cus_123"))), HttpStatus.OK);
        
        when(restTemplate.exchange(
                contains("/customers"), eq(HttpMethod.GET), any(HttpEntity.class), any(ParameterizedTypeReference.class)))
                .thenReturn(mockCustomerResponse);

        // Mock 2: createPayment (POST) -> Lança HttpClientErrorException
        when(restTemplate.exchange(
                contains("/payments"), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.BAD_REQUEST, "Invalid Split"));

        // Execução & Verificação
        PaymentGatewayException exception = assertThrows(
                PaymentGatewayException.class,
                () -> asaasGatewayService.createTransaction(payment, "wal_123", 9000, 1000)
        );

        assertTrue(exception.getMessage().contains("Erro no Gateway de Pagamento"));
    }

    @Test
    @DisplayName("Deve criar conta de recebedor (Onboarding) com sucesso")
    void shouldCreateRecipientAccountSuccessfully() {
        // Mock 1: createAccount (POST) -> Retorna a conta/wallet
        ResponseEntity<Map<String, Object>> mockAccountResponse = new ResponseEntity<>(
                Map.of("id", "acct_123", "walletId", "wal_123"), HttpStatus.OK);
        
        when(restTemplate.exchange(
                contains("/accounts"), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class)))
                .thenReturn(mockAccountResponse);

        // Mock 2: configureBankAccount (POST) -> Retorna sucesso
        ResponseEntity<Map<String, Object>> mockBankResponse = new ResponseEntity<>(Map.of(), HttpStatus.OK);
        
        when(restTemplate.exchange(
                contains("/bankAccountInfo"), eq(HttpMethod.POST), any(HttpEntity.class), any(ParameterizedTypeReference.class)))
                .thenReturn(mockBankResponse);

        // Execução
        String walletId = asaasGatewayService.createRecipientAccount(tutor, bankData);

        // Verificações
        assertEquals("wal_123", walletId);
    }

    @Test
    @DisplayName("Deve bloquear criação de conta se faltarem dados de KYC")
    void shouldBlockOnboardingIfKycDataIsMissing() {
        // Remove um dado obrigatório (ex: Endereço)
        tutor.getUser().setAddress(null);

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> asaasGatewayService.createRecipientAccount(tutor, bankData)
        );

        assertTrue(exception.getMessage().contains("Dados cadastrais incompletos"));
        assertTrue(exception.getMessage().contains("Endereço"));
        
        // Garante que não chamou a API externa se bloqueou no Fail-Fast
        verify(restTemplate, never()).exchange(anyString(), any(HttpMethod.class), any(HttpEntity.class), any(ParameterizedTypeReference.class));
    }

    @Test
    @DisplayName("Deve executar transferFunds (Atualmente sem chamada rest mapeada)")
    void shouldExecuteTransferFundsWithoutCrashing() {
        // Como o método atual só loga informações, ele não deve estourar erro
        assertDoesNotThrow(() -> asaasGatewayService.transferFunds("wal_123", 5000));
    }

    @Test
    @DisplayName("Deve retornar PaymentStatus PENDING no mock")
    void shouldReturnPendingStatus() {
        assertEquals(PaymentStatus.PENDING, asaasGatewayService.getPaymentStatus("ext-123"));
    }
}