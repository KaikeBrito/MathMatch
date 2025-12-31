-- 1. Alterar tabela de usuários para saber se o email foi verificado
ALTER TABLE users 
ADD COLUMN is_email_verified BOOLEAN DEFAULT FALSE;

-- 2. Criar tabela de Tokens de Confirmação de Email
CREATE TABLE confirmation_tokens (
    id UUID PRIMARY KEY,
    token VARCHAR(255) NOT NULL UNIQUE,
    created_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    confirmed_at TIMESTAMP WITHOUT TIME ZONE, -- Null se ainda não usou
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE
);

-- Índice para buscar o token rapidamente na URL
CREATE INDEX idx_conf_token ON confirmation_tokens(token);