-- Compat: o código atual usa Subject como entidade (tabela 'subjects') e associação ManyToMany.
-- Em bases antigas, existia apenas 'tutor_subjects' (VARCHAR). Aqui normalizamos se necessário.
CREATE TABLE IF NOT EXISTS subjects (
    id UUID PRIMARY KEY,
    name VARCHAR(255) NOT NULL UNIQUE
);

-- Associação Tutor <-> Subject usada pelo domínio atual (TutorProfile.subjects)
CREATE TABLE IF NOT EXISTS tutors_subjects_association (
    tutor_id UUID NOT NULL,
    subject_id UUID NOT NULL,

    CONSTRAINT fk_tutor_subjects_tutor FOREIGN KEY (tutor_id) REFERENCES tutor_profiles(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_tutor_subjects_subject FOREIGN KEY (subject_id) REFERENCES subjects(id) ON DELETE RESTRICT,
    CONSTRAINT pk_tutors_subjects_association PRIMARY KEY (tutor_id, subject_id)
);

-- Migração de dados do modelo legado (tutor_subjects) para o catálogo normalizado (se existir).
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.tables
        WHERE table_schema = 'public' AND table_name = 'tutor_subjects'
    ) THEN
        INSERT INTO subjects (id, name)
        SELECT uuid_generate_v4(), ts.subject
        FROM tutor_subjects ts
        ON CONFLICT (name) DO NOTHING;

        INSERT INTO tutors_subjects_association (tutor_id, subject_id)
        SELECT ts.user_id, s.id
        FROM tutor_subjects ts
        JOIN subjects s ON s.name = ts.subject
        ON CONFLICT DO NOTHING;
    END IF;
END $$;

-- Student Profile (1:1 com users, mesmo padrão do tutor_profiles)
CREATE TABLE student_profiles (
    user_id UUID PRIMARY KEY,

    -- Dados de negócio do estudante (perfil)
    grade VARCHAR(50),

    CONSTRAINT fk_student_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

-- Matérias de interesse do aluno (reuso do catálogo subjects)
CREATE TABLE student_subjects_interest (
    student_id UUID NOT NULL,
    subject_id UUID NOT NULL,

    CONSTRAINT fk_student_subjects_student FOREIGN KEY (student_id) REFERENCES student_profiles(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_student_subjects_subject FOREIGN KEY (subject_id) REFERENCES subjects(id) ON DELETE RESTRICT,
    CONSTRAINT pk_student_subjects_interest PRIMARY KEY (student_id, subject_id)
);

CREATE INDEX idx_student_subjects_subject ON student_subjects_interest(subject_id);

-- Catálogo de conquistas
CREATE TABLE achievement_definitions (
    id UUID PRIMARY KEY,
    code VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    criteria_type VARCHAR(60) NOT NULL,
    threshold INTEGER NOT NULL,
    active BOOLEAN DEFAULT TRUE,
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- Conquistas conquistadas pelo aluno (join table)
CREATE TABLE student_achievements (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL,
    achievement_id UUID NOT NULL,
    earned_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_student_achievements_student FOREIGN KEY (student_id) REFERENCES student_profiles(user_id) ON DELETE CASCADE,
    CONSTRAINT fk_student_achievements_achievement FOREIGN KEY (achievement_id) REFERENCES achievement_definitions(id) ON DELETE CASCADE,
    CONSTRAINT uq_student_achievement UNIQUE (student_id, achievement_id)
);

CREATE INDEX idx_student_achievements_student ON student_achievements(student_id);

-- Checkpoint idempotente para processar aulas concluídas por tempo (CONFIRMED + slot.endTime < now)
CREATE TABLE booking_completion_events (
    booking_id UUID PRIMARY KEY,
    processed_at TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT NOW(),

    CONSTRAINT fk_booking_completion_booking FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE CASCADE
);

