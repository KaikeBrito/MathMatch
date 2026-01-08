package com.example.mathmatch.modules.payment.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.booking.service.MeetingLinkService;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.payment.dto.PaymentRequest;
import com.example.mathmatch.modules.payment.dto.PaymentResponse;
import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.gateway.GatewayResponse;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.PaymentMethod;
import com.example.mathmatch.modules.payment.model.PaymentStatus;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.tutor.model.AvailabilitySlot;
import com.example.mathmatch.modules.tutor.model.TutorProfile;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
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
import org.springframework.web.server.ResponseStatusException;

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
    @Mock private TutorProfileRepository tutorProfileRepository;
    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    private User student;
    private TutorProfile tutor;
    private Booking booking;

    @BeforeEach
    void setup() {
        ReflectionTestUtils.setField(paymentService, "platformFeePercentage", 0.10);

        student = new User();
        student.setId(UUID.randomUUID());
        student.setName("Student Name");
        student.setEmail("student@email.com");

        User tutorUser = new User();
        tutorUser.setName("Tutor Name");

        tutor = new TutorProfile();
        tutor.setId(UUID.randomUUID());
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
    }

    @Test
    @DisplayName("Deve iniciar pagamento com sucesso e calcular taxas corretamente")
    void shouldInitPaymentSuccessfully() {
        // Arrange
        PaymentRequest request = new PaymentRequest(booking.getId(), PaymentMethod.PIX);
        GatewayResponse gatewayResponse = GatewayResponse.builder()
                .externalId("ext-123")
                .qrCodePayload("qrcode") 
                .paymentUrl("url")      
                .build();
        
        when(bookingRepository.findById(booking.getId())).thenReturn(Optional.of(booking));
        when(paymentRepository.findActivePaymentByBookingId(booking.getId())).thenReturn(Optional.empty());
        when(paymentGateway.createTransaction(any(Payment.class))).thenReturn(gatewayResponse);
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));

        // Act
        PaymentResponse response = paymentService.initPayment(student.getId(), request);

        // Assert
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
        // Arrange
        WebhookEvent event = new WebhookEvent("evt-1", "ext-123", "PAYMENT_APPROVED", "sla");
        Payment payment = Payment.builder()
                .id(UUID.randomUUID())
                .booking(booking)
                .status(PaymentStatus.PENDING)
                .netAmountCents(9000)
                .build();

        // Mock do Redis (Idempotência)
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("webhook::evt-1"), anyString(), any(Duration.class)))
                .thenReturn(true); // É a primeira vez

        when(paymentRepository.findByExternalReference("ext-123")).thenReturn(Optional.of(payment));
        when(meetingLinkService.generateMeetingLink()).thenReturn("https://meet.jit.si/link");

        // Act
        paymentService.processWebhook(event);

        // Assert
        assertEquals(PaymentStatus.APPROVED, payment.getStatus());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals("https://meet.jit.si/link", booking.getMeetingUrl());

        verify(tutorProfileRepository).incrementBalance(tutor.getId(), 9000);
        verify(notificationService).sendPaymentConfirmation(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    @DisplayName("Deve ignorar webhook duplicado (Idempotência)")
    void shouldIgnoreDuplicateWebhook() {
        // Arrange
        WebhookEvent event = new WebhookEvent("evt-1", "ext-123", "PAYMENT_APPROVED", "sla1");

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        // Redis retorna false (chave já existe)
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);

        // Act
        paymentService.processWebhook(event);

        // Assert
        verify(paymentRepository, never()).findByExternalReference(anyString());
        verify(tutorProfileRepository, never()).incrementBalance(any(), anyInt());
    }

    @Test
    @DisplayName("Deve forçar reconciliação aprovando pagamento quando gateway confirma sucesso")
    void shouldForceReconciliationToApproved() {
        // Arrange
        UUID paymentId = UUID.randomUUID();
        Payment payment = Payment.builder()
                .id(paymentId)
                .booking(booking)
                .status(PaymentStatus.PENDING)
                .externalReference("ext-123")
                .netAmountCents(9000)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(payment));
        when(paymentGateway.getPaymentStatus("ext-123")).thenReturn(PaymentStatus.APPROVED);
        when(meetingLinkService.generateMeetingLink()).thenReturn("link");

        // Act
        PaymentResponse response = paymentService.forceReconciliation(paymentId);

        // Assert
        assertEquals(PaymentStatus.APPROVED, response.getStatus());
        verify(tutorProfileRepository).incrementBalance(tutor.getId(), 9000);
    }
}