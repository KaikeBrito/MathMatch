package com.example.mathmatch.modules.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.config.properties.PaymentProperties;
import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.payment.dto.GatewayResponse;
import com.example.mathmatch.modules.payment.dto.PaymentRequest;
import com.example.mathmatch.modules.payment.dto.PaymentResponse;
import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.Wallet;
import com.example.mathmatch.modules.payment.model.WalletTransaction;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.payment.repository.WalletTransactionRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @InjectMocks
    private PaymentService paymentService;

    @Mock private PaymentRepository paymentRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private PaymentGateway paymentGateway;
    @Mock private NotificationService notificationService;
    
    @Mock private WalletRepository walletRepository;
    @Mock private WalletTransactionRepository walletTransactionRepository;
    @Mock private InvoiceService invoiceService;
    
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    @Mock private ObjectProvider<PaymentService> paymentServiceProvider;
    @Mock private PaymentProperties paymentProperties;

    private User student;
    private TutorProfile tutor;
    private Booking booking;
    private Wallet wallet;

    @BeforeEach
    void setup() {
        TransactionSynchronizationManager.initSynchronization();
        
        lenient().when(paymentProperties.getPlatformFeePercentage()).thenReturn(0.10);
        lenient().when(paymentProperties.getWebhookSecret()).thenReturn("secret");
        lenient().when(paymentProperties.hasHmacSecret()).thenReturn(true);
        lenient().when(paymentProperties.hasWebhookAccessToken()).thenReturn(false);
        
        student = new User();
        student.setId(UUID.randomUUID());
        student.setName("Student Name");
        student.setEmail("student@email.com");

        User tutorUser = new User();
        tutorUser.setId(UUID.randomUUID());
        tutorUser.setName("Tutor Name");

        tutor = new TutorProfile();
        tutor.setId(tutorUser.getId()); 
        tutor.setUser(tutorUser);

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now().plusDays(1));
        slot.setEndTime(LocalDateTime.now().plusHours(1));
        
        booking = Booking.builder()
                .id(UUID.randomUUID())
                .student(student)
                .tutor(tutor)
                .priceAtBookingCents(10000) 
                .status(BookingStatus.PENDING_PAYMENT)
                .slot(slot)
                .build();

        wallet = Wallet.builder()
                .tutor(tutor)
                .gatewayAccountId("acct_123")
                .gatewayStatus(WalletGatewayStatus.ACTIVE)
                .balanceCents(0)
                .build();
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    @Test
    @DisplayName("Deve iniciar pagamento com sucesso e calcular taxas corretamente")
    void shouldInitPaymentSuccessfully() {
        PaymentRequest request = new PaymentRequest(booking.getId(), PaymentMethod.PIX);
        GatewayResponse gatewayResponse = GatewayResponse.builder()
                .externalId("ext-123")
                .qrCodePayload("qrcode")
                .paymentUrl("url")
                .build();
        
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(paymentRepository.findActivePaymentByBookingId(booking.getId())).thenReturn(Optional.empty());
        
        when(walletRepository.findByTutorId(tutor.getId())).thenReturn(Optional.of(wallet));

        when(paymentGateway.createTransaction(any(Payment.class), anyString(), anyInt(), anyInt()))
                .thenReturn(gatewayResponse);
        
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        PaymentResponse response = paymentService.initPayment(student.getId(), request);

        assertNotNull(response);
        assertEquals(booking.getId(), response.bookingId());
        assertEquals("qrcode", response.qrCode());
        
        verify(paymentRepository, times(2)).save(argThat(payment -> 
            payment.getGrossAmountCents() == 10000 &&
            payment.getPlatformFeeCents() == 1000 &&
            payment.getNetAmountCents() == 9000 &&
            payment.getExternalReference().equals("ext-123")
        ));
    }

    @Test
    @DisplayName("Deve processar webhook de aprovação corretamente")
    void shouldProcessApprovalWebhook() {
        String payload = "{\"id\":\"evt-1\"}";
        String validSignature = generateHmacSha256(payload, "secret");
        WebhookEvent event = WebhookEvent.builder()
                .id("evt-1")
                .externalId("ext-123")
                .eventType("PAYMENT_APPROVED")
                .build();

        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .status(PaymentStatus.PENDING)
                .netAmountCents(9000)
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(paymentRepository.findByExternalReference("ext-123")).thenReturn(Optional.of(payment));
        when(paymentRepository.findByIdWithLock(payment.getId())).thenReturn(Optional.of(payment));

        when(walletRepository.findByTutorIdWithLock(tutor.getId())).thenReturn(Optional.of(wallet));

        when(paymentServiceProvider.getObject()).thenReturn(paymentService);

        paymentService.processWebhook(event, null, validSignature, payload);

        triggerAfterCommit();
        
        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        
        // Verifica se o meeting url se manteve nulo, já que agora usamos arquitetura JIT
        assertNull(booking.getMeetingUrl());

        assertEquals(9000, wallet.getBalanceCents());
        verify(walletRepository).save(wallet);
        verify(walletTransactionRepository).save(any(WalletTransaction.class));
        verify(invoiceService).generatePlatformInvoice(payment.getId());
    }
    
    // =========================================================================
    // NOVOS TESTES PARA COBRIR LINHAS ALTERADAS (NEW CODE) NO SONARQUBE
    // =========================================================================

    @Test
    @DisplayName("Deve lançar UNPROCESSABLE_CONTENT se tutor não configurou a carteira")
    void shouldThrowExceptionWhenTutorWalletNotFound() {
        PaymentRequest request = new PaymentRequest(booking.getId(), PaymentMethod.PIX);
        
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(paymentRepository.findActivePaymentByBookingId(booking.getId())).thenReturn(Optional.empty());
        
        when(walletRepository.findByTutorId(tutor.getId())).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.initPayment(student.getId(), request)
        );

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, exception.getStatusCode());
        assertTrue(exception.getReason().contains("O tutor ainda não configurou a carteira"));
    }

    @Test
    @DisplayName("Deve lançar UNPROCESSABLE_CONTENT se carteira do tutor estiver inativa/pendente")
    void shouldThrowExceptionWhenTutorWalletIsNotActive() {
        PaymentRequest request = new PaymentRequest(booking.getId(), PaymentMethod.PIX);
        
        wallet.setGatewayStatus(WalletGatewayStatus.PENDING);
        
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(paymentRepository.findActivePaymentByBookingId(booking.getId())).thenReturn(Optional.empty());
        when(walletRepository.findByTutorId(tutor.getId())).thenReturn(Optional.of(wallet));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> paymentService.initPayment(student.getId(), request)
        );

        assertEquals(HttpStatus.UNPROCESSABLE_CONTENT, exception.getStatusCode());
        assertTrue(exception.getReason().contains("cadastro bancário pendente/irregular"));
    }

    @Test
    @DisplayName("Deve forçar reconciliação e aprovar pagamento pendente")
    void shouldForceReconciliationAndApprovePayment() {
        Payment pendingPayment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .status(PaymentStatus.PENDING)
                .externalReference("ext-reconcile-123")
                .grossAmountCents(10000) 
                .netAmountCents(9000)    
                .build();

        when(paymentRepository.findById(pendingPayment.getId())).thenReturn(Optional.of(pendingPayment));
        when(paymentRepository.findByIdWithLock(pendingPayment.getId())).thenReturn(Optional.of(pendingPayment));
        when(paymentGateway.getPaymentStatus("ext-reconcile-123")).thenReturn(PaymentStatus.APPROVED);
        when(walletRepository.findByTutorIdWithLock(tutor.getId())).thenReturn(Optional.of(wallet));
        
        when(paymentServiceProvider.getObject()).thenReturn(paymentService);

        paymentService.forceReconciliation(pendingPayment.getId());

        verify(paymentServiceProvider, times(1)).getObject();
        verify(walletRepository).save(wallet);
    }

    @Test
    @DisplayName("Deve processar webhook só com asaas-access-token (documentação Asaas)")
    void shouldProcessWebhookWithAccessTokenOnly() {
        when(paymentProperties.hasHmacSecret()).thenReturn(false);
        when(paymentProperties.hasWebhookAccessToken()).thenReturn(true);
        when(paymentProperties.getWebhookAccessToken()).thenReturn("asaas-token-xyz");

        String payload = "{\"id\":\"evt-2\"}";
        WebhookEvent event = WebhookEvent.builder()
                .id("evt-2")
                .externalId("ext-123")
                .eventType("PAYMENT_APPROVED")
                .build();

        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .status(PaymentStatus.PENDING)
                .netAmountCents(9000)
                .build();

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(paymentRepository.findByExternalReference("ext-123")).thenReturn(Optional.of(payment));
        when(paymentRepository.findByIdWithLock(payment.getId())).thenReturn(Optional.of(payment));
        when(walletRepository.findByTutorIdWithLock(tutor.getId())).thenReturn(Optional.of(wallet));
        when(paymentServiceProvider.getObject()).thenReturn(paymentService);

        paymentService.processWebhook(event, "asaas-token-xyz", null, payload);

        triggerAfterCommit();
        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
    }

    @Test
    @DisplayName("Webhook com asaas-access-token incorreto deve retornar 401")
    void shouldRejectWebhookWhenAccessTokenMismatch() {
        when(paymentProperties.hasWebhookAccessToken()).thenReturn(true);
        when(paymentProperties.getWebhookAccessToken()).thenReturn("expected");

        WebhookEvent event = WebhookEvent.builder()
                .id("evt-3")
                .externalId("ext-123")
                .eventType("PAYMENT_APPROVED")
                .build();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> paymentService.processWebhook(event, "wrong", null, "{}"));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());
    }

    private String generateHmacSha256(String data, String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key.getBytes(), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(data.getBytes()));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void triggerAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCommit();
            }
        }
    }
}