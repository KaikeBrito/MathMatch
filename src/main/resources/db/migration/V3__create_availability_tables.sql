-- Tabela de Disponibilidade do tuto para conseguir agendar aula.
CREATE TABLE availability_slots (
    id UUID PRIMARY KEY,
    tutor_id UUID NOT NULL REFERENCES tutor_profiles(user_id) ON DELETE CASCADE,
    start_time TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    end_time TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    is_booked BOOLEAN DEFAULT FALSE,
    
    -- CAMPO NOVO PARA CONCORRÊNCIA
    version BIGINT DEFAULT 0 NOT NULL, 
    
    CONSTRAINT check_times CHECK (end_time > start_time)
);

-- Índice para buscar rapidamente "Todos os horários livres do Tutor X depois de hoje"
CREATE INDEX idx_availability_tutor_date ON availability_slots(tutor_id, start_time);