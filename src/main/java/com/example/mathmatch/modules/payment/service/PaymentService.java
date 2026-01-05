package com.example.mathmatch.modules.payment.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.NotificationService;
import com.example.mathmatch.modules.payment.dto.PaymentRequest;
import com.example.mathmatch.modules.payment.dto.PaymentResponse;
import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.gateway.GatewayResponse;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.PaymentStatus;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final PaymentGateway paymentGateway;
    private final NotificationService notificationService; 

    private static final double PLATFORM_FEE_PERCENTAGE = 0.20; 

    @Transactional
    public PaymentResponse initPayment(UUID userId, PaymentRequest request) {
        Booking booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada"));

        if (!booking.getStudent().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não pode pagar a reserva de outro aluno.");
        }

        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Esta reserva não está aguardando pagamento.");
        }

        var existingPayment = paymentRepository.findActivePaymentByBookingId(booking.getId());
        if (existingPayment.isPresent()) {
            return mapToResponse(existingPayment.get(), null);
        }

        int grossAmount = booking.getPriceAtBookingCents();
        int platformFee = (int) Math.round(grossAmount * PLATFORM_FEE_PERCENTAGE);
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

    @Transactional
    public void processWebhook(WebhookEvent event) {
        Payment payment = paymentRepository.findByExternalReference(event.getExternalId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado via referência externa"));

        if (payment.getStatus() == PaymentStatus.APPROVED && "PAYMENT_APPROVED".equals(event.getEventType())) {
            return;
        }

        switch (event.getEventType()) {
            case "PAYMENT_APPROVED":
                executePaymentApproval(payment);
                break;

            case "PAYMENT_DECLINED":
            case "PAYMENT_FAILED":
                payment.setStatus(PaymentStatus.FAILED);
                paymentRepository.save(payment);
                break;

            default:
                System.out.println("⚠️ Evento desconhecido: " + event.getEventType());
        }
    }

    /**
     * Método administrativo para corrigir falhas de Webhook.
     * Consulta o Gateway manualmente e atualiza o sistema se necessário.
     */
    @Transactional
    public PaymentResponse forceReconciliation(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado"));

        if (payment.getStatus() == PaymentStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Este pagamento já está aprovado.");
        }

        if (payment.getExternalReference() == null) {
             throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Pagamento sem referência externa para consultar.");
        }

        PaymentStatus realStatus = paymentGateway.getPaymentStatus(payment.getExternalReference());

        if (realStatus == PaymentStatus.APPROVED) {
            executePaymentApproval(payment); // Lógica centralizada
            System.out.println("✅ Reconciliação Manual: Pagamento Aprovado com Sucesso!");
        } else {
             payment.setStatus(realStatus);
             paymentRepository.save(payment);
        }

        return mapToResponse(payment, null);
    }

    /**
     * Centraliza TODA a lógica de aprovação.
     * Garante que Webhook e Reconciliação Manual façam exatamente a mesma coisa.
     */
    private void executePaymentApproval(Payment payment) {
        Booking booking = payment.getBooking();

        payment.setStatus(PaymentStatus.APPROVED);
        booking.setStatus(BookingStatus.CONFIRMED);

        paymentRepository.save(payment);
        bookingRepository.save(booking);

        try {
            notificationService.sendPaymentConfirmation(
                    booking.getStudent().getEmail(),
                    booking.getStudent().getName(),
                    booking.getTutor().getUser().getName(),
                    booking.getSlot().getStartTime().toString()
            );
        } catch (Exception e) {
            System.err.println("Erro ao enviar notificação: " + e.getMessage());
        }
    }

    private PaymentResponse mapToResponse(Payment payment, GatewayResponse gatewayRes) {
        String url = (gatewayRes != null) ? gatewayRes.getPaymentUrl() : "https://mathmatch.com/pay/" + payment.getExternalReference();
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