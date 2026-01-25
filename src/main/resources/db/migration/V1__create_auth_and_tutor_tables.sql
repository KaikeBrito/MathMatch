-- Habilita a extensão de UUID (caso o banco não tenha nativo, útil para Postgres antigo)
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 1. Tabela de Usuários (Base para Alunos e Tutores)
CREATE TABLE users (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(50) NOT NULL, -- 'STUDENT', 'TUTOR', 'ADMIN'
    cpf VARCHAR(14) UNIQUE,   -- CPF deve ser único no sistema
    phone VARCHAR(20),        -- Necessário para notificações do Asaas
    birth_date DATE,          -- Necessário para validação KYC (Know Your Customer)
    active BOOLEAN DEFAULT TRUE,
    is_email_verified BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- Índice para login rápido
CREATE INDEX idx_users_email ON users(email);
-- Índice para busca por CPF
CREATE INDEX idx_users_cpf ON users(cpf);

-- 2. Tabela de Perfil do Professor
-- Contém os novos campos: photo_url e balance_cents
CREATE TABLE tutor_profiles (
    user_id UUID PRIMARY KEY, -- O ID do perfil é o mesmo ID do usuário (1:1)
    
    bio TEXT,
    hourly_rate_cents INTEGER,
    verified BOOLEAN DEFAULT FALSE,
    
    -- Mídia e Documentos
    photo_url VARCHAR(255),
    certification_url VARCHAR(255),
    
    -- Reputação (Calculados via triggers ou batch jobs)
    average_rating DOUBLE PRECISION DEFAULT 0.0,
    review_count INTEGER DEFAULT 0,

    -- Constraint
    CONSTRAINT fk_tutor_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- 4. Tabela de Matérias do Professor (ElementCollection)
-- Permite que um professor tenha várias matérias: ["Cálculo 1", "Álgebra"]
CREATE TABLE tutor_subjects (
    user_id UUID NOT NULL,
    subject VARCHAR(100) NOT NULL,
    
    CONSTRAINT fk_tutor_subjects_profile 
        FOREIGN KEY (user_id) REFERENCES tutor_profiles(user_id) ON DELETE CASCADE
);

-- Índice para buscar professores por matéria rapidamente
CREATE INDEX idx_tutor_subjects_subject ON tutor_subjects(subject);

-- Índices para performance
CREATE INDEX idx_users_email ON users(email);