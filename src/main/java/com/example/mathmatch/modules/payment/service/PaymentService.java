package com.example.mathmatch.modules.payment.service;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.booking.model.Booking;
import com.example.mathmatch.modules.booking.model.BookingStatus;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.booking.service.MeetingLinkService;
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
    private final MeetingLinkService meetingLinkService;

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository walletTransactionRepository;
    
    private final InvoiceService invoiceService;
    
    private final StringRedisTemplate redisTemplate; 

    @Lazy
    @Autowired
    private PaymentService self;

    @Value("${application.payment.platform-fee-percentage}")
    private double platformFeePercentage;

    @Value("${application.payment.webhook-secret}")
    private String webhookSecret;

    
    @PostConstruct
    public void init() {
        log.info("🔑 [DEBUG] Webhook Secret carregado: '{}'", webhookSecret);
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
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, 
                        "O tutor ainda não configurou a carteira."));

        if (tutorWallet.getGatewayStatus() != WalletGatewayStatus.ACTIVE) {
             throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, 
                     "O tutor está com cadastro bancário pendente/irregular. Escolha outro horário ou tutor.");
        }

        int grossAmount = booking.getPriceAtBookingCents();
        int platformFee = (int) Math.round(grossAmount * platformFeePercentage);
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
    public void processWebhook(WebhookEvent event, String signatureHeader, String rawPayload) {
        
        validateWebhookSignature(signatureHeader, rawPayload);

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
                self.executePaymentApproval(payment);
            } else if (isFailedEvent(event.eventType())) {
                handlePaymentFailure(payment);
            } 
        } finally {
            redisTemplate.delete(idempotencyKey); 
        }
    }

    private void validateWebhookSignature(String signatureHeader, String payload) {
        if (signatureHeader == null || webhookSecret == null) {
            log.error("Configuração de segurança de webhook incompleta.");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Erro de configuração de segurança");
        }
        try {
            Mac sha256_HMAC = Mac.getInstance("HmacSHA256");
            SecretKeySpec secret_key = new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            sha256_HMAC.init(secret_key);

            byte[] hash = sha256_HMAC.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String expectedSignature = HexFormat.of().formatHex(hash);

            if (!expectedSignature.equals(signatureHeader)) { 
                log.error("🚨 [SEGURANÇA] Assinatura de Webhook Inválida!");
                log.error("   ➡️ Recebido (Header): {}", signatureHeader);
                log.error("   ➡️ Calculado (Local): {}", expectedSignature);
                log.error("   💡 Dica: Verifique se 'application.payment.webhook-secret' no YML é igual ao Token de Webhook no Painel do Asaas.");
                
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Assinatura inválida");
            }
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Erro criptográfico interno");
        }
    }

    private void handleAccountUpdate(WebhookEvent event) {
        // ... (código mantido) ...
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
        if (payment.getStatus() == PaymentStatus.APPROVED) return;

        Booking booking = payment.getBooking();

        payment.setStatus(PaymentStatus.APPROVED);
        booking.setStatus(BookingStatus.CONFIRMED);

        String videoLink = meetingLinkService.generateMeetingLink();
        booking.setMeetingUrl(videoLink);

        paymentRepository.save(payment);
        bookingRepository.save(booking);

        Wallet wallet = walletRepository.findByTutorIdWithLock(booking.getTutor().getId())
                .orElseThrow(() -> new IllegalStateException("Carteira não encontrada."));
        wallet.deposit(payment.getNetAmountCents());
        walletRepository.save(wallet);
        
        walletTransactionRepository.save(WalletTransaction.builder()
                .tutor(wallet.getTutor())
                .type(TransactionType.CREDIT)
                .status(TransactionStatus.COMPLETED)
                .amountCents(payment.getNetAmountCents())
                .balanceAfterCents(wallet.getBalanceCents())
                .description("Aula confirmada: " + booking.getStudent().getName())
                .build());

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invoiceService.generatePlatformInvoice(payment.getId());
                
                log.info("📄 Solicitação de NF enviada (Async) para Pagamento {}", payment.getId());
            }
        });
        String formattedDate = DateUtils.formatDateTime(booking.getSlot().getStartTime());
        try {
            notificationService.sendPaymentConfirmation(
                    booking.getStudent().getEmail(),
                    booking.getStudent().getName(),
                    booking.getTutor().getUser().getName(),
                    formattedDate,
                    videoLink
            );
        } catch (Exception e) {
            log.error("🔥 Erro não bloqueante ao enviar email: {}", e.getMessage());
        }
        
        log.info("💰 Pagamento Aprovado. Tutor: {}, Valor Líquido: {}", booking.getTutor().getId(), payment.getNetAmountCents());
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
            self.executePaymentApproval(payment);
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