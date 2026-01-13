--Tabela de Carteira (wallets)
CREATE TABLE wallets (
    id UUID PRIMARY KEY,
    
    tutor_id UUID NOT NULL UNIQUE, -- 1 Carteira por Tutor
    
    balance_cents INTEGER DEFAULT 0 NOT NULL,
    currency VARCHAR(3) DEFAULT 'BRL',
    
    -- Integração com Gateway de Pagamento
    gateway_account_id VARCHAR(255), -- ID da conta conectada (ex: acct_123)
    gateway_status VARCHAR(50) DEFAULT 'PENDING', -- PENDING, ACTIVE, REJECTED
    
    status VARCHAR(50) DEFAULT 'ACTIVE', -- ACTIVE, FROZEN
    
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    version BIGINT, -- Para Optimistic Locking (segurança extra)

    CONSTRAINT fk_wallet_tutor 
        FOREIGN KEY (tutor_id) REFERENCES tutor_profiles(user_id) ON DELETE CASCADE
);

-- Transações da carteira
CREATE TABLE wallet_transactions (
    id UUID PRIMARY KEY,
    
    tutor_id UUID NOT NULL,
    
    type VARCHAR(50) NOT NULL, -- CREDIT, DEBIT, REFUND
    status VARCHAR(50) NOT NULL, -- PROCESSING, COMPLETED, FAILED
    
    amount_cents INTEGER NOT NULL,
    balance_after_cents INTEGER NOT NULL, -- Snapshot do saldo após transação
    
    description VARCHAR(255),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_transaction_tutor 
        FOREIGN KEY (tutor_id) REFERENCES tutor_profiles(user_id)
);

-- Índice para extrato ordenado por data
CREATE INDEX idx_wallet_transactions_tutor_date ON wallet_transactions(tutor_id, created_at DESC);