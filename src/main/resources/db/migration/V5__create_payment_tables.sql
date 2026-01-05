CREATE TABLE payments (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL REFERENCES bookings(id),
    
    -- Identificador no Gateway (ex: 'pay_982348723')
    -- Pode ser nulo no início, atualizado quando o gateway responder
    external_reference VARCHAR(255),
    
    payment_method VARCHAR(50) NOT NULL, -- 'PIX', 'CREDIT_CARD'
    
    -- A Matemática do Split (Tudo em Centavos)
    gross_amount_cents INTEGER NOT NULL,  -- Total pago pelo aluno
    platform_fee_cents INTEGER NOT NULL,  -- Sua parte
    net_amount_cents INTEGER NOT NULL,    -- Parte do Professor
    
    status VARCHAR(50) NOT NULL, -- PENDING, APPROVED, FAILED, REFUNDED
    
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- Índices Críticos
CREATE INDEX idx_payments_booking ON payments(booking_id);
CREATE INDEX idx_payments_external_ref ON payments(external_reference); -- Vital para o Webhook achar rápido