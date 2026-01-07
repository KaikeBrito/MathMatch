-- Habilita a extensão de UUID (caso o banco não tenha nativo, útil para Postgres antigo)
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 1. Tabela de Usuários (Base para Alunos e Tutores)
CREATE TABLE users (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL, -- 'STUDENT', 'TUTOR', 'ADMIN'
    active BOOLEAN DEFAULT TRUE,
    is_email_verified BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- Índice para login rápido
CREATE INDEX idx_users_email ON users(email);

-- 2. Tabela de Tokens de Recuperação de Senha (Esqueci a Senha)
CREATE TABLE password_reset_tokens (
    id UUID PRIMARY KEY,
    token VARCHAR(255) NOT NULL UNIQUE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expiry_date TIMESTAMP WITHOUT TIME ZONE NOT NULL
);

-- 3. Tabela de Perfil do Professor
-- Contém os novos campos: photo_url e balance_cents
CREATE TABLE tutor_profiles (
    id UUID PRIMARY KEY, -- ID da Entidade TutorProfile
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    
    bio TEXT,
    hourly_rate_cents INTEGER,
    subjects VARCHAR(500),
    verified BOOLEAN DEFAULT FALSE,
    
    -- NOVOS CAMPOS (Upload e Financeiro)
    photo_url VARCHAR(500),
    balance_cents INTEGER DEFAULT 0 NOT NULL,
    
    -- Campos de Reputação
    average_rating DOUBLE PRECISION DEFAULT 0.0,
    review_count INTEGER DEFAULT 0
);

-- 4. Tabela de Matérias do Professor (ElementCollection)
-- Permite que um professor tenha várias matérias: ["Cálculo 1", "Álgebra"]
CREATE TABLE tutor_subjects (
    user_id UUID NOT NULL REFERENCES tutor_profiles(user_id) ON DELETE CASCADE,
    subject VARCHAR(100) NOT NULL
);

-- Índices para performance
CREATE INDEX idx_users_email ON users(email);