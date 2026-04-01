-- Preferência de método de pagamento do aluno (read-model da tela)
ALTER TABLE student_profiles
    ADD COLUMN IF NOT EXISTS preferred_payment_method VARCHAR(30);

