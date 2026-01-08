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
import com.example.mathmatch.modules.payment.model.PaymentStatus;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.tutor.repository.TutorProfileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final PaymentGateway paymentGateway;
    private final NotificationService notificationService;
    private final MeetingLinkService meetingLinkService;
    private final TutorProfileRepository tutorProfileRepository;
    
    private final StringRedisTemplate redisTemplate; 

    @Value("${application.payment.platform-fee-percentage}")
    private double platformFeePercentage;

    @Transactional
    public PaymentResponse initPayment(UUID userId, PaymentRequest request) {
        Booking booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada"));

        if (booking.getStatus() == BookingStatus.CANCELED_BY_SYSTEM) {
             throw new ResponseStatusException(HttpStatus.GONE, "Esta reserva expirou.");
        }

        if (!booking.getStudent().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acesso negado.");
        }

        var existingPayment = paymentRepository.findActivePaymentByBookingId(booking.getId());
        if (existingPayment.isPresent()) {
            return mapToResponse(existingPayment.get(), null);
        }

        int grossAmount = booking.getPriceAtBookingCents();
        int platformFee = (int) Math.round(grossAmount * platformFeePercentage);
        int netAmount = grossAmount - platformFee;

        Payment payment = Payment.builder()
                .booking(booking)
                .method(request.getMethod())
                .grossAmountCents(grossAmount)
                .platformFeeCents(platformFee)
                .netAmountCents(netAmount)
                .status(PaymentStatus.PENDING)
                .build();

        payment = paymentRepository.save(payment);

        GatewayResponse gatewayRes = paymentGateway.createTransaction(payment);

        payment.setExternalReference(gatewayRes.getExternalId());
        paymentRepository.save(payment);

        return mapToResponse(payment, gatewayRes);
    }

    /**
     * Processa Webhooks com Idempotência via Redis.
     * Evita que dois requests simultâneos do gateway processem o mesmo pagamento.
     */
    @Transactional
    public void processWebhook(WebhookEvent event) {
        String idempotencyKey = "webhook::" + event.getId();

        Boolean isFirstProcessing = redisTemplate.opsForValue()
                .setIfAbsent(idempotencyKey, "PROCESSING", Duration.ofMinutes(5));

        if (Boolean.FALSE.equals(isFirstProcessing)) {
            log.warn("⚠️ Webhook duplicado ignorado: {}", event.getId());
            return;
        }

        try {
            Payment payment = paymentRepository.findByExternalReference(event.getExternalId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado"));

            if (payment.getStatus() == PaymentStatus.APPROVED && isApprovedEvent(event.getEventType())) {
                log.info("ℹ️ Pagamento já estava aprovado: {}", payment.getId());
                return;
            }

            if (isApprovedEvent(event.getEventType())) {
                executePaymentApproval(payment);
            } else if (isFailedEvent(event.getEventType())) {
                handlePaymentFailure(payment);
            } else {
                log.warn("⚠️ Evento desconhecido: {}", event.getEventType());
            }
        } finally {
            // Opcional: Remover chave se quiser permitir reprocessamento em caso de erro, 
            // mas geralmente deixamos expirar para evitar loops de erro.
            // redisTemplate.delete(idempotencyKey); 
        }
    }

    private boolean isApprovedEvent(String eventType) {
        return "PAYMENT_APPROVED".equalsIgnoreCase(eventType) || "status.succeeded".equalsIgnoreCase(eventType);
    }

    private boolean isFailedEvent(String eventType) {
        return "PAYMENT_DECLINED".equalsIgnoreCase(eventType) || "PAYMENT_FAILED".equalsIgnoreCase(eventType);
    }

    private void handlePaymentFailure(Payment payment) {
        log.info("❌ Pagamento falhou: {}", payment.getId());
        payment.setStatus(PaymentStatus.FAILED);
        paymentRepository.save(payment);
    }

    @Transactional
    public void executePaymentApproval(Payment payment) {
        if (payment.getStatus() == PaymentStatus.APPROVED) return;

        Booking booking = payment.getBooking();

        payment.setStatus(PaymentStatus.APPROVED);
        booking.setStatus(BookingStatus.CONFIRMED);

        String videoLink = meetingLinkService.generateMeetingLink();
        booking.setMeetingUrl(videoLink);

        paymentRepository.save(payment);
        bookingRepository.save(booking);

        tutorProfileRepository.incrementBalance(
                booking.getTutor().getId(),
                payment.getNetAmountCents()
        );
        
        log.info("💰 Saldo creditado (Atomic): R$ {} para Tutor {}", 
                payment.getNetAmountCents() / 100.0, booking.getTutor().getId());

        try {
            notificationService.sendPaymentConfirmation(
                    booking.getStudent().getEmail(),
                    booking.getStudent().getName(),
                    booking.getTutor().getUser().getName(),
                    booking.getSlot().getStartTime().toString(),
                    videoLink
            );
        } catch (Exception e) {
            log.error("🔥 Erro não bloqueante ao enviar email: {}", e.getMessage());
        }
    }

    @Transactional
    public PaymentResponse forceReconciliation(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado"));

        if (payment.getStatus() == PaymentStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pagamento já aprovado.");
        }
        
        if (payment.getExternalReference() == null) {
             payment.setStatus(PaymentStatus.FAILED);
             paymentRepository.save(payment);
             throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pagamento não inicializado no gateway.");
        }

        PaymentStatus realStatus = paymentGateway.getPaymentStatus(payment.getExternalReference());
        
        if (realStatus == PaymentStatus.APPROVED) {
            executePaymentApproval(payment);
        } else if (realStatus == PaymentStatus.FAILED) {
            handlePaymentFailure(payment);
        }

        return mapToResponse(payment, null);
    }

    private PaymentResponse mapToResponse(Payment payment, GatewayResponse gatewayRes) {
        String url = (gatewayRes != null) ? gatewayRes.getPaymentUrl() : null;
        String qr = (gatewayRes != null) ? gatewayRes.getQrCodePayload() : null;
                
        return PaymentResponse.builder()
                .paymentId(payment.getId())
                .bookingId(payment.getBooking().getId())
                .amountCents(payment.getGrossAmountCents())
                .status(payment.getStatus())
                .checkoutUrl(url)
                .qrCode(qr)
                .build();
    }
}