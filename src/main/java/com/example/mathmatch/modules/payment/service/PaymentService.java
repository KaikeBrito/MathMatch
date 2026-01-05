package com.example.mathmatch.modules.payment.service;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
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

    private static final double PLATFORM_FEE_PERCENTAGE = 0.20;

    @Transactional
    public PaymentResponse initPayment(UUID userId, PaymentRequest request) {
        Booking booking = bookingRepository.findById(request.getBookingId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva não encontrada"));

        if (!booking.getStudent().getId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Você não pode pagar a reserva de outro aluno.");
        }

        if (booking.getStatus() != BookingStatus.PENDING_PAYMENT) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Esta reserva não está aguardando pagamento (Status atual: " + booking.getStatus() + ")");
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
    
    @Transactional
    public void processWebhook(WebhookEvent event) {
        Payment payment = paymentRepository.findByExternalReference(event.getExternalId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado via referência externa"));

        if (payment.getStatus() == PaymentStatus.APPROVED && "PAYMENT_APPROVED".equals(event.getEventType())) {
            return;
        }

        Booking booking = payment.getBooking();

        switch (event.getEventType()) {
            case "PAYMENT_APPROVED":
                payment.setStatus(PaymentStatus.APPROVED);
                
                booking.setStatus(BookingStatus.CONFIRMED);
                System.out.println("✅ Aula CONFIRMADA! Aluno: " + booking.getStudent().getName() + " | Prof: " + booking.getTutor().getUser().getName());
                break;

            case "PAYMENT_DECLINED":
            case "PAYMENT_FAILED":
                payment.setStatus(PaymentStatus.FAILED);
                break;

            default:
                System.out.println("⚠️ Evento de webhook desconhecido: " + event.getEventType());
        }

        paymentRepository.save(payment);
        bookingRepository.save(booking);
    }
}