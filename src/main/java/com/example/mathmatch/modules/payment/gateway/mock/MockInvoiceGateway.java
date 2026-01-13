package com.example.mathmatch.modules.payment.gateway.mock;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.payment.gateway.InvoiceGateway;
import com.example.mathmatch.modules.payment.model.Invoice;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Slf4j
@Component
public class MockInvoiceGateway implements InvoiceGateway {

    @Override
    public String issueInvoice(Invoice invoice, User taker) {
        log.info("🏢 [FISCAL MOCK] Conectando à Prefeitura...");
        log.info("   ↳ Emitente: MathMatch Tecnologia LTDA (CNPJ: 00.000.000/0001-99)");
        log.info("   ↳ Tomador: {} (CPF/Email: {})", taker.getName(), taker.getEmail());
        log.info("   ↳ Valor do Serviço (Taxa): R$ {}", invoice.getAmountCents() / 100.0);
        log.info("   ↳ Descrição: Intermediação de serviços educacionais - Ref. Pagamento {}", invoice.getPayment().getId());

        try {
            Thread.sleep(800); 
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        String fakeInvoiceNumber = "NFS-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        
        log.info("✅ [FISCAL MOCK] Nota Fiscal emitida com sucesso! Protocolo: {}", fakeInvoiceNumber);
        
        return fakeInvoiceNumber;
    }
}