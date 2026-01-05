-- Criação da tabela de agendamentos
CREATE TABLE bookings (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES users(id),
    tutor_id UUID NOT NULL REFERENCES tutor_profiles(user_id),
    slot_id UUID NOT NULL UNIQUE REFERENCES availability_slots(id), -- Unique garante 1 booking por slot
    
    price_at_booking_cents INTEGER NOT NULL,
    status VARCHAR(50) NOT NULL,
    meeting_url VARCHAR(500),
    
    created_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW(),
    updated_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW()
);

-- Índices de Performance:
-- 1. Para o Aluno ver "Minhas Aulas" rápido
CREATE INDEX idx_bookings_student ON bookings(student_id);

-- 2. Para o Professor ver "Minha Agenda" rápido
CREATE INDEX idx_bookings_tutor ON bookings(tutor_id);

-- 3. Para o Sistema achar aulas "PENDENTES" que precisam expirar
CREATE INDEX idx_bookings_status ON bookings(status);