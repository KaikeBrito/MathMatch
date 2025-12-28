-- Habilita extensão para gerar UUIDs se necessário (postgres)
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- Tabela de Usuários (Auth Module)
CREATE TABLE users (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL, -- 'STUDENT' ou 'TUTOR'
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    active BOOLEAN DEFAULT TRUE
);

-- Tabela de Perfil do Professor (Tutor Module)
CREATE TABLE tutor_profiles (
    user_id UUID PRIMARY KEY REFERENCES users(id),
    bio TEXT,
    hourly_rate_cents INTEGER, -- Preço em centavos (ex: 5000 = R$ 50,00)
    certification_url VARCHAR(500), -- Link para o PDF/Imagem no S3
    verified BOOLEAN DEFAULT FALSE,
    subjects TEXT[] -- Array de strings no Postgres para matérias
);

-- Índices para performance
CREATE INDEX idx_users_email ON users(email);