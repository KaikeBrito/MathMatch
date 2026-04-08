-- =============================================================================
-- V14: Sistema de verificação de certificados de tutores
-- =============================================================================

-- 1. Tabela de certificados enviados por tutores
CREATE TABLE tutor_certificates (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tutor_id UUID NOT NULL REFERENCES tutor_profiles(user_id) ON DELETE CASCADE,
    type VARCHAR(30) NOT NULL,
    title VARCHAR(200) NOT NULL,
    institution VARCHAR(200),
    file_url VARCHAR(500) NOT NULL,
    original_file_name VARCHAR(255),
    uploaded_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_tutor_certificates_tutor ON tutor_certificates(tutor_id);

-- 2. Adicionar coluna de status de verificação
ALTER TABLE tutor_profiles
    ADD COLUMN verification_status VARCHAR(30) NOT NULL DEFAULT 'PENDING_DOCUMENTS';

-- 3. Migrar dados existentes do booleano para o enum
UPDATE tutor_profiles SET verification_status = 'APPROVED' WHERE verified = true;
UPDATE tutor_profiles SET verification_status = 'PENDING_DOCUMENTS' WHERE verified = false;

-- 4. Remover colunas antigas
ALTER TABLE tutor_profiles DROP COLUMN verified;
ALTER TABLE tutor_profiles DROP COLUMN certification_url;

-- 5. Trilha de auditoria para revisões administrativas
CREATE TABLE verification_reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tutor_id UUID NOT NULL REFERENCES tutor_profiles(user_id) ON DELETE CASCADE,
    reviewer_id UUID NOT NULL REFERENCES users(id),
    previous_status VARCHAR(30) NOT NULL,
    new_status VARCHAR(30) NOT NULL,
    notes TEXT,
    reviewed_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_verification_reviews_tutor ON verification_reviews(tutor_id);
CREATE INDEX idx_verification_reviews_reviewer ON verification_reviews(reviewer_id);
