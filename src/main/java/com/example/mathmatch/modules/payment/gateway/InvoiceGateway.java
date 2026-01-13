package com.example.mathmatch.modules.payment.gateway;

import com.example.mathmatch.modules.payment.model.Invoice;
import com.example.mathmatch.modules.auth.model.User;

public interface InvoiceGateway {
    String issueInvoice(Invoice invoice, User taker); 
}