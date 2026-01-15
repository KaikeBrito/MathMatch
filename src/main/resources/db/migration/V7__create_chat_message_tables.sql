-- Tabela Mensagens de Chat
CREATE TABLE chat_messages (
    id UUID PRIMARY KEY,
    sender_id UUID NOT NULL REFERENCES users(id),
    recipient_id UUID NOT NULL REFERENCES users(id),
    booking_id UUID REFERENCES bookings(id), -- Adicionado: FK para Booking
    
    content VARCHAR(1000) NOT NULL,          -- Ajustado: Limite de caracteres
    is_read BOOLEAN DEFAULT FALSE,
    sent_at TIMESTAMP WITHOUT TIME ZONE DEFAULT NOW() -- Renomeado: timestamp -> sent_at
);

-- Índices para performance
CREATE INDEX idx_chat_sender ON chat_messages(sender_id);
CREATE INDEX idx_chat_recipient ON chat_messages(recipient_id);
CREATE INDEX idx_chat_booking ON chat_messages(booking_id); -- Novo índice para buscas por booking

-- Índice composto para histórico (Cobre sender+recipient e ordenação)
CREATE INDEX idx_chat_history ON chat_messages(sender_id, recipient_id, sent_at DESC);