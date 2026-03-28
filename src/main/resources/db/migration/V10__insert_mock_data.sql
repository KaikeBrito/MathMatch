-- ====================================================================================
-- SCRIPT DE SEED: Populando o banco de dados para ambiente de Desenvolvimento/Testes
-- ====================================================================================

-- Limpeza absoluta e garantida (O CASCADE resolve os problemas de chave estrangeira)
TRUNCATE TABLE 
    chat_messages, reviews, invoices, payments, bookings, 
    availability_slots, wallets, tutors_subjects_association, 
    tutor_profiles, users, subjects 
RESTART IDENTITY CASCADE;

-- 1. Matérias (Subjects)
INSERT INTO subjects (id, name) VALUES
('55555555-5555-5555-5555-555555555551', 'Cálculo I'),
('55555555-5555-5555-5555-555555555552', 'Álgebra Linear'),
('55555555-5555-5555-5555-555555555553', 'Física Clássica'),
('55555555-5555-5555-5555-555555555554', 'Geometria Analítica')
ON CONFLICT DO NOTHING;

-- 2. Usuários (Senha de todos: 123456)
INSERT INTO users (id, name, email, password_hash, role, active, is_email_verified, cpf, phone, created_at) VALUES
('11111111-1111-1111-1111-111111111111', 'Isaac Newton', 'newton.tutor@mathmatch.com', '$2a$12$tVsfrbP6hz1OUYyDiWLVSeLg6hq19Q.j1UVpDAeE1W.hGXb6ePGDq', 'TUTOR', true, true, '11122233344', '11999999999', NOW()),
('22222222-2222-2222-2222-222222222222', 'Alan Turing', 'alan.turing@mathmatch.com', '$2a$12$tVsfrbP6hz1OUYyDiWLVSeLg6hq19Q.j1UVpDAeE1W.hGXb6ePGDq', 'TUTOR', true, true, '55566677788', '11888888888', NOW()),
('33333333-3333-3333-3333-333333333333', 'Maria da Silva', 'maria.aluna@mathmatch.com', '$2a$12$tVsfrbP6hz1OUYyDiWLVSeLg6hq19Q.j1UVpDAeE1W.hGXb6ePGDq', 'STUDENT', true, true, '99988877766', '11777777777', NOW())
ON CONFLICT DO NOTHING;

-- 3. Perfis de Tutor
INSERT INTO tutor_profiles (user_id, average_rating, bio, certification_url, hourly_rate_cents, photo_url, review_count, verified) VALUES
('11111111-1111-1111-1111-111111111111', 4.8, 'Pai do Cálculo e da Física Clássica.', 'https://link.com/cert1', 6000, 'https://ui-avatars.com/api/?name=Isaac+Newton', 15, true),
('22222222-2222-2222-2222-222222222222', 5.0, 'Pai da Computação.', 'https://link.com/cert2', 12000, 'https://ui-avatars.com/api/?name=Alan+Turing', 42, true)
ON CONFLICT DO NOTHING;

-- 4. Associação Tutor-Matéria
INSERT INTO tutors_subjects_association (tutor_id, subject_id) VALUES
('11111111-1111-1111-1111-111111111111', '55555555-5555-5555-5555-555555555551'),
('22222222-2222-2222-2222-222222222222', '55555555-5555-5555-5555-555555555552')
ON CONFLICT DO NOTHING;

-- 5. Carteiras
INSERT INTO wallets (id, tutor_id, balance_cents, currency, gateway_account_id, gateway_status, status, version, created_at, updated_at) VALUES
(gen_random_uuid(), '11111111-1111-1111-1111-111111111111', 0, 'BRL', 'acct_mocked_1', 'ACTIVE', 'ACTIVE', 0, NOW(), NOW()),
(gen_random_uuid(), '22222222-2222-2222-2222-222222222222', 0, 'BRL', 'acct_mocked_2', 'ACTIVE', 'ACTIVE', 0, NOW(), NOW())
ON CONFLICT DO NOTHING;

-- 6. Horários (Slots) - Fixados com datas no futuro
INSERT INTO availability_slots (id, tutor_id, start_time, end_time, is_booked, version) VALUES
(gen_random_uuid(), '11111111-1111-1111-1111-111111111111', CURRENT_DATE + INTERVAL '1 day 14 hours', CURRENT_DATE + INTERVAL '1 day 15 hours', false, 0),
(gen_random_uuid(), '22222222-2222-2222-2222-222222222222', CURRENT_DATE + INTERVAL '1 day 18 hours', CURRENT_DATE + INTERVAL '1 day 19 hours', false, 0)
ON CONFLICT DO NOTHING;