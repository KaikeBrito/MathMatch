package com.example.mathmatch.modules.payment.service;

import java.util.UUID;

import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.mathmatch.modules.payment.enums.InvoiceStatus;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.model.Invoice;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.repository.InvoiceRepository;
import com.example.mathmatch.modules.payment.repository.PaymentRepository;

import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceGateway invoiceGateway;
    private final PaymentRepository paymentRepository;
    /**
     * Gera a nota fiscal da TAXA DA PLATAFORMA (Nossa receita).
     * @Async para não travar a resposta do Webhook de pagamento.
     */
    @Async
    @Transactional
    public void generatePlatformInvoice(UUID paymentId) {
        log.info("🧾 Iniciando emissão de NF para pagamento: {}", paymentId);

        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new EntityNotFoundException("Pagamento não encontrado"));
        
        Invoice invoice = Invoice.builder()
                .payment(payment)
                .amountCents(payment.getPlatformFeeCents())
                .status(InvoiceStatus.PROCESSING)
                .build();

        invoiceRepository.save(invoice);

        try {
            String externalRef = invoiceGateway.issueInvoice(invoice, payment.getBooking().getTutor().getUser());
            
            invoice.setExternalInvoiceNumber(externalRef);
            invoice.setStatus(InvoiceStatus.ISSUED);
            invoice.setPdfUrl("https://nfe.prefeitura.sp.gov.br/pdf/" + externalRef);
            
            invoiceRepository.save(invoice);
            log.info("✅ NF emitida com sucesso! Ref: {}", externalRef);

        } catch (Exception e) {
            log.error("❌ Erro ao emitir NF", e.getMessage());
            invoice.setStatus(InvoiceStatus.ERROR);
            invoiceRepository.save(invoice);
        }
    }
}