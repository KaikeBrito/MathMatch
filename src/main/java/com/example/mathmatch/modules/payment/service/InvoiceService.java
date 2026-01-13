package com.example.mathmatch.modules.payment.service;

import com.example.mathmatch.modules.payment.enums.InvoiceStatus;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.model.Invoice;
import com.example.mathmatch.modules.payment.model.Payment;
import com.example.mathmatch.modules.payment.repository.InvoiceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
public class InvoiceService {

    private final InvoiceRepository invoiceRepository;
    private final InvoiceGateway invoiceGateway; // Mock por enquanto

    /**
     * Gera a nota fiscal da TAXA DA PLATAFORMA (Nossa receita).
     * @Async para não travar a resposta do Webhook de pagamento.
     */
    @Async
    @Transactional
    public void generatePlatformInvoice(Payment payment) {
        log.info("🧾 Iniciando emissão de NF para pagamento: {}", payment.getId());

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
            invoice.setPdfUrl("https://nfe.prefeitura.sp.gov.br/pdf/" + externalRef); // Mock URL
            
            invoiceRepository.save(invoice);
            log.info("✅ NF emitida com sucesso! Ref: {}", externalRef);

        } catch (Exception e) {
            log.error("❌ Erro ao emitir NF", e);
            invoice.setStatus(InvoiceStatus.ERROR);
            invoiceRepository.save(invoice);
        }
    }
}