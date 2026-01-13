package com.example.mathmatch.modules.payment.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.booking.service.MeetingLinkService;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.payment.dto.PaymentRequest;
import com.example.mathmatch.modules.payment.dto.PaymentResponse;
import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.enums.PaymentMethod;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.gateway.GatewayResponse;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.*;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.payment.repository.WalletTransactionRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.auth.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @InjectMocks
    private PaymentService paymentService;

    @Mock private PaymentRepository paymentRepository;
    @Mock private BookingRepository bookingRepository;
    @Mock private PaymentGateway paymentGateway;
    @Mock private NotificationService notificationService;
    @Mock private MeetingLinkService meetingLinkService;
    
    // Novos Mocks Necessários
    @Mock private WalletRepository walletRepository;
    @Mock private WalletTransactionRepository walletTransactionRepository;
    @Mock private InvoiceService invoiceService;
    
    // Redis Template deve ser o StringRedisTemplate pois é usado para idempotência (chave simples)
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    private User student;
    private TutorProfile tutor;
    private Booking booking;
    private Wallet wallet;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(paymentService, "platformFeePercentage", 0.10);
        ReflectionTestUtils.setField(paymentService, "webhookSecret", "secret");

        student = new User();
        student.setId(UUID.randomUUID());
        student.setName("Student Name");
        student.setEmail("student@email.com");

        User tutorUser = new User();
        tutorUser.setId(UUID.randomUUID());
        tutorUser.setName("Tutor Name");

        tutor = new TutorProfile();
        tutor.setId(tutorUser.getId()); // ID igual ao user para simplificar
        tutor.setUser(tutorUser);

        AvailabilitySlot slot = new AvailabilitySlot();
        slot.setStartTime(LocalDateTime.now().plusDays(1));
        slot.setEndTime(LocalDateTime.now().plusHours(1));
        
        booking = Booking.builder()
                .id(UUID.randomUUID())
                .student(student)
                .tutor(tutor)
                .priceAtBookingCents(10000) // R$ 100,00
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
        
        // Mock da Wallet
        when(walletRepository.findByTutorId(tutor.getId())).thenReturn(Optional.of(wallet));

        // Mock do Gateway aceitando os novos parâmetros de split
        when(paymentGateway.createTransaction(any(Payment.class), anyString(), anyInt(), anyInt()))
                .thenReturn(gatewayResponse);
        
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        PaymentResponse response = paymentService.initPayment(student.getId(), request);

        assertNotNull(response);
        assertEquals(booking.getId(), response.getBookingId());
        assertEquals("qrcode", response.getQrCode());
        
        // Verifica cálculo de taxas (10% de 10000 = 1000)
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
        // Assinatura HMAC Fake (A validação real acontece no método, mas mockamos aqui se precisasse)
        // Como o método validateWebhookSignature lança erro se falhar, precisamos gerar um hash válido ou 
        // mockar a validação interna. Porém, como é private, vamos assumir sucesso no teste unitário 
        // ou você pode usar um gerador HMAC real aqui.
        // SIMPLIFICAÇÃO: Neste teste unitário, vamos focar na lógica de negócio e ignorar a validação de assinatura
        // mockando o comportamento se fosse possível, mas como é private, vamos gerar um hash válido.
        
        String validSignature = generateHmacSha256(payload, "secret");
        WebhookEvent event = new WebhookEvent();
        event.setId("evt-1");
        event.setExternalId("ext-123");
        event.setEventType("PAYMENT_APPROVED");

        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .status(PaymentStatus.PENDING)
                .netAmountCents(9000)
                .build();

        // Mocks
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        when(paymentRepository.findByExternalReference("ext-123")).thenReturn(Optional.of(payment));
        when(meetingLinkService.generateMeetingLink()).thenReturn("https://meet.jit.si/link");
        
        // Mock do Wallet Lock para crédito
        when(walletRepository.findByTutorIdWithLock(tutor.getId())).thenReturn(Optional.of(wallet));

        paymentService.processWebhook(event, validSignature, payload);

        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals("https://meet.jit.si/link", booking.getMeetingUrl());

        // Verifica crédito na wallet
        assertEquals(9000, wallet.getBalanceCents());
        verify(walletRepository).save(wallet);
        verify(walletTransactionRepository).save(any(WalletTransaction.class));
        verify(invoiceService).generatePlatformInvoice(payment);
    }

    // Helper para gerar assinatura HMAC válida para o teste
    private String generateHmacSha256(String data, String key) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(key.getBytes(), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(data.getBytes()));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}