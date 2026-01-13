CREATE TABLE bank_accounts (
    id UUID PRIMARY KEY,
    
    -- Relacionamento @OneToOne com TutorProfile
    tutor_id UUID NOT NULL UNIQUE,
    
    -- Dados do PIX
    pix_key VARCHAR(255) NOT NULL,
    pix_key_type VARCHAR(50) NOT NULL, -- ex: CPF, EMAIL, RANDOM, PHONE

    -- Constraints
    CONSTRAINT fk_bank_account_tutor 
        FOREIGN KEY (tutor_id) REFERENCES tutor_profiles(user_id) ON DELETE CASCADE
);

-- Índice para buscar dados bancários rapidamente pelo ID do tutor
CREATE INDEX idx_bank_accounts_tutor ON bank_accounts(tutor_id);


CREATE TABLE invoices (
    id UUID PRIMARY KEY,
    
    -- Relacionamento @OneToOne com Payment
    payment_id UUID NOT NULL UNIQUE,
    
    -- Dados da NF
    external_invoice_number VARCHAR(255), -- Número da NF na prefeitura/gateway
    pdf_url VARCHAR(500),                 -- Link para download
    
    -- Enum InvoiceStatus
    status VARCHAR(50) CHECK (status IN ('PENDING', 'PROCESSING', 'ISSUED', 'ERROR')),
    
    -- Valor da NF (Geralmente a taxa da plataforma)
    amount_cents INTEGER NOT NULL,
    
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    -- Constraints
    CONSTRAINT fk_invoice_payment 
        FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE CASCADE
);

-- Índice para buscar NF pelo ID do pagamento
CREATE INDEX idx_invoices_payment ON invoices(payment_id);