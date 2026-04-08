package com.example.mathmatch.modules.payment.service;

import java.nio.charset.StandardCharsets;

import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.config.properties.PaymentProperties;
import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.notifications.service.NotificationService;
import com.example.mathmatch.modules.payment.dto.GatewayResponse;
import com.example.mathmatch.modules.payment.dto.PaymentRequest;
import com.example.mathmatch.modules.payment.dto.PaymentResponse;
import com.example.mathmatch.modules.payment.dto.WebhookEvent;
import com.example.mathmatch.modules.payment.enums.PaymentStatus;
import com.example.mathmatch.modules.payment.enums.TransactionStatus;
import com.example.mathmatch.modules.payment.enums.TransactionType;
import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.gateway.PaymentGateway;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.model.Wallet;
import com.example.mathmatch.modules.payment.model.WalletTransaction;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;
import com.example.mathmatch.modules.payment.repository.WalletRepository;
import com.example.mathmatch.modules.payment.repository.WalletTransactionRepository;
import com.example.mathmatch.shared.utils.DateUtils;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final BookingRepository bookingRepository;
    private final PaymentGateway paymentGateway;
    private final NotificationService notificationService;

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    
    private final InvoiceService invoiceService;
    
    private final StringRedisTemplate redisTemplate; 

    private final ObjectProvider<PaymentService> paymentServiceProvider;
    private final PaymentProperties paymentProperties;

    
    @PostConstruct
    public void init() {
        log.info("Payment webhook: asaas-access-token={}, HMAC secret={}",
                paymentProperties.hasWebhookAccessToken(),
                paymentProperties.hasHmacSecret());
    }
    
    @Transactional
    public PaymentResponse initPayment(UUID userId, PaymentRequest request) {
        Booking booking = bookingRepository.findById(request.bookingId())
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

        Wallet tutorWallet = walletRepository.findByTutorId(booking.getTutor().getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, 
                        "O tutor ainda não configurou a carteira."));

        if (tutorWallet.getGatewayStatus() != WalletGatewayStatus.ACTIVE) {
             throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, 
                     "O tutor está com cadastro bancário pendente/irregular. Escolha outro horário ou tutor.");
        }

        int grossAmount = booking.getPriceAtBookingCents();
        int platformFee = (int) Math.round(grossAmount * paymentProperties.getPlatformFeePercentage());
        int netAmount = grossAmount - platformFee;

        Payment payment = Payment.builder()
                .booking(booking)
                .method(request.method())
                .grossAmountCents(grossAmount)
                .platformFeeCents(platformFee)
                .netAmountCents(netAmount)
                .status(PaymentStatus.PENDING)
                .build();

        payment = paymentRepository.save(payment);

        GatewayResponse gatewayRes = paymentGateway.createTransaction(
                payment, 
                tutorWallet.getGatewayAccountId(),
                netAmount,    
                platformFee     
        );

        payment.setExternalReference(gatewayRes.externalId());
        paymentRepository.save(payment);

        return mapToResponse(payment, gatewayRes);
    }

    @Transactional
    public void processWebhook(WebhookEvent event, String asaasAccessTokenHeader, String signatureHeader, String rawPayload) {

        validateWebhookSecurity(asaasAccessTokenHeader, signatureHeader, rawPayload);

        String idempotencyKey = "webhook::" + event.id();
        Boolean isFirstProcessing = redisTemplate.opsForValue()
                .setIfAbsent(idempotencyKey, "PROCESSING", Duration.ofMinutes(5));

        if (Boolean.FALSE.equals(isFirstProcessing)) {
            log.warn("⚠️ Webhook duplicado ignorado: {}", event.id());
            return;
        }

        try {
            if ("ACCOUNT_UPDATED".equalsIgnoreCase(event.eventType())) {
                handleAccountUpdate(event);
                return;
            }

            Payment payment = paymentRepository.findByExternalReference(event.externalId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pagamento não encontrado"));

            if (payment.getStatus() == PaymentStatus.APPROVED && isApprovedEvent(event.eventType())) {
                return;
            }

            if (isApprovedEvent(event.eventType())) {
                paymentServiceProvider.getObject().executePaymentApproval(payment);
            } else if (isFailedEvent(event.eventType())) {
                handlePaymentFailure(payment);
            }

            redisTemplate.opsForValue().set(idempotencyKey, "COMPLETED", Duration.ofHours(24));
        } catch (Exception e) {
            redisTemplate.delete(idempotencyKey);
            throw e;
        }
    }

    private void validateWebhookSecurity(String asaasAccessTokenHeader, String signatureHeader, String payload) {
        if (!paymentProperties.hasWebhookAccessToken() && !paymentProperties.hasHmacSecret()) {
            log.error("Webhook: nenhum mecanismo de segurança configurado.");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Erro de configuração de segurança");
        }

        if (paymentProperties.hasWebhookAccessToken()) {
            String expected = paymentProperties.getWebhookAccessToken();
            if (!constantTimeEquals(expected, asaasAccessTokenHeader)) {
                log.error("🚨 [SEGURANÇA] asaas-access-token inválido ou ausente.");
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token de webhook inválido");
            }
        }

        if (paymentProperties.hasHmacSecret()) {
            validateWebhookHmacSignature(signatureHeader, payload);
        }
    }

    private static boolean constantTimeEquals(String expected, String actual) {
        byte[] a = expected == null ? new byte[0] : expected.getBytes(StandardCharsets.UTF_8);
        byte[] b = actual == null ? new byte[0] : actual.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(a, b);
    }

    private void validateWebhookHmacSignature(String signatureHeader, String payload) {
        String webhookSecret = paymentProperties.getWebhookSecret();
        if (signatureHeader == null || signatureHeader.isBlank()) {
            log.error("Header de assinatura HMAC ausente (asaas-request-signature).");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Assinatura obrigatória");
        }
        try {
            Mac sha256Hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            sha256Hmac.init(secretKey);

            byte[] hash = sha256Hmac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String expectedSignature = HexFormat.of().formatHex(hash);

            String received = signatureHeader.trim();
            if (!constantTimeEquals(expectedSignature.toLowerCase(), received.toLowerCase())) {
                log.error("🚨 [SEGURANÇA] Assinatura HMAC de webhook inválida.");
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Assinatura inválida");
            }
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Erro criptográfico interno");
        }
    }

    private void handleAccountUpdate(WebhookEvent event) {
        String gatewayAccountId = event.accountId(); 
        String status = event.payloadStatus();

        walletRepository.findByGatewayAccountId(gatewayAccountId).ifPresent(wallet -> {
            if ("active".equalsIgnoreCase(status) || "verified".equalsIgnoreCase(status)) {
                wallet.setGatewayStatus(WalletGatewayStatus.ACTIVE);
                log.info("✅ Conta do Tutor {} aprovada (KYC).", wallet.getTutor().getId());
            } else if ("rejected".equalsIgnoreCase(status) || "disabled".equalsIgnoreCase(status)) {
                wallet.setGatewayStatus(WalletGatewayStatus.REJECTED);
                log.warn("❌ Conta do Tutor {} rejeitada ou suspensa.", wallet.getTutor().getId());
            }
            walletRepository.save(wallet);
        });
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
        Payment lockedPayment = paymentRepository.findByIdWithLock(payment.getId())
                .orElseThrow(() -> new IllegalStateException("Pagamento não encontrado: " + payment.getId()));

        if (lockedPayment.getStatus() == PaymentStatus.APPROVED) return;

        Booking booking = lockedPayment.getBooking();

        lockedPayment.setStatus(PaymentStatus.APPROVED);
        booking.setStatus(BookingStatus.CONFIRMED);

        paymentRepository.save(lockedPayment);
        bookingRepository.save(booking);

        Wallet wallet = walletRepository.findByTutorIdWithLock(booking.getTutor().getId())
                .orElseThrow(() -> new IllegalStateException("Carteira não encontrada."));
        wallet.deposit(lockedPayment.getNetAmountCents());
        walletRepository.save(wallet);
        
        walletTransactionRepository.save(WalletTransaction.builder()
                .tutor(wallet.getTutor())
                .type(TransactionType.CREDIT)
                .status(TransactionStatus.COMPLETED)
                .amountCents(lockedPayment.getNetAmountCents())
                .balanceAfterCents(wallet.getBalanceCents())
                .description("Aula confirmada: " + booking.getStudent().getName())
                .build());

        final UUID paymentId = lockedPayment.getId();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invoiceService.generatePlatformInvoice(paymentId);
                
                log.info("📄 Solicitação de NF enviada (Async) para Pagamento {}", paymentId);
            }
        });
        
        String formattedDate = DateUtils.formatDateTime(booking.getSlot().getStartTime());
        
        String frontendAppUrl = "https://app.mathmatch.com/dashboard/bookings/" + booking.getId();
        
        try {
            notificationService.sendPaymentConfirmation(
                    booking.getStudent().getEmail(),
                    booking.getStudent().getName(),
                    booking.getTutor().getUser().getName(),
                    formattedDate,
                    frontendAppUrl
            );
        } catch (Exception e) {
            log.error("🔥 Erro não bloqueante ao enviar email: {}", e.getMessage());
        }
        
        log.info("💰 Pagamento Aprovado. Tutor: {}, Valor Líquido: {}", booking.getTutor().getId(), lockedPayment.getNetAmountCents());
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
            paymentServiceProvider.getObject().executePaymentApproval(payment);
        } else if (realStatus == PaymentStatus.FAILED) {
            handlePaymentFailure(payment); 
        }

        return mapToResponse(payment, null);
    }

    private PaymentResponse mapToResponse(Payment payment, GatewayResponse gatewayRes) {
        String url = (gatewayRes != null) ? gatewayRes.paymentUrl() : null;
        String qr = (gatewayRes != null) ? gatewayRes.qrCodePayload() : null;
                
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