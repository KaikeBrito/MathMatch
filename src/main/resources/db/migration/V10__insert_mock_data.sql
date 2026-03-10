-- ====================================================================================
-- SCRIPT DE SEED: Populando o banco de dados para ambiente de Desenvolvimento/Testes
-- ====================================================================================

-- 1. Matérias (Subjects)
INSERT INTO subjects (id, name) VALUES
('55555555-5555-5555-5555-555555555551', 'Cálculo I'),
('55555555-5555-5555-5555-555555555552', 'Álgebra Linear'),
('55555555-5555-5555-5555-555555555553', 'Física Clássica'),
('55555555-5555-5555-5555-555555555554', 'Geometria Analítica')
ON CONFLICT DO NOTHING;

-- ====================================================================================
-- 2. Usuários 
-- ATENÇÃO: A senha para TODOS os usuários abaixo é: 123456
-- (O hash BCrypt foi gerado previamente para economizar CPU na inicialização)
-- ====================================================================================

-- Tutores
INSERT INTO users (id, name, email, password_hash, role, active, is_email_verified, cpf, phone, created_at) VALUES
('11111111-1111-1111-1111-111111111111', 'Isaac Newton', 'newton.tutor@mathmatch.com', '$2a$10$XURPShQNCsLjp1ESc2laoObo9QZDhxz73hJPaEv7/cBha4pk0AgP.', 'TUTOR', true, true, '11122233344', '11999999999', NOW()),
('22222222-2222-2222-2222-222222222222', 'Alan Turing', 'alan.turing@mathmatch.com', '$2a$10$XURPShQNCsLjp1ESc2laoObo9QZDhxz73hJPaEv7/cBha4pk0AgP.', 'TUTOR', true, true, '55566677788', '11888888888', NOW())
ON CONFLICT DO NOTHING;

-- Alunos
INSERT INTO users (id, name, email, password_hash, role, active, is_email_verified, cpf, phone, created_at) VALUES
('33333333-3333-3333-3333-333333333333', 'Maria da Silva', 'maria.aluna@mathmatch.com', '$2a$10$XURPShQNCsLjp1ESc2laoObo9QZDhxz73hJPaEv7/cBha4pk0AgP.', 'STUDENT', true, true, '99988877766', '11777777777', NOW()),
('44444444-4444-4444-4444-444444444444', 'João Souza', 'joao.aluno@mathmatch.com', '$2a$10$XURPShQNCsLjp1ESc2laoObo9QZDhxz73hJPaEv7/cBha4pk0AgP.', 'STUDENT', true, true, '44433322211', '11666666666', NOW())
ON CONFLICT DO NOTHING;

-- ====================================================================================
-- 3. Perfis de Tutor (Tutor Profiles)
-- ====================================================================================
INSERT INTO tutor_profiles (user_id, average_rating, bio, certification_url, hourly_rate_cents, photo_url, review_count, verified) VALUES
('11111111-1111-1111-1111-111111111111', 4.8, 'Pai do Cálculo e da Física Clássica. Abordagem rigorosa e teórica para alunos de exatas.', 'https://link.com/cert1', 6000, 'https://ui-avatars.com/api/?name=Isaac+Newton', 15, true),
('22222222-2222-2222-2222-222222222222', 5.0, 'Pai da Computação. Dou aulas de Álgebra Linear e Lógica focadas no nível superior.', 'https://link.com/cert2', 12000, 'https://ui-avatars.com/api/?name=Alan+Turing', 42, true)
ON CONFLICT DO NOTHING;

-- ====================================================================================
-- 4. Associação Tutor <-> Matéria
-- ====================================================================================
INSERT INTO tutors_subjects_association (tutor_id, subject_id) VALUES
('11111111-1111-1111-1111-111111111111', '55555555-5555-5555-5555-555555555551'), -- Newton ensina Cálculo I
('11111111-1111-1111-1111-111111111111', '55555555-5555-5555-5555-555555555553'), -- Newton ensina Física
('22222222-2222-2222-2222-222222222222', '55555555-5555-5555-5555-555555555552'), -- Turing ensina Álgebra Linear
('22222222-2222-2222-2222-222222222222', '55555555-5555-5555-5555-555555555551')  -- Turing também ensina Cálculo I
ON CONFLICT DO NOTHING;

-- ====================================================================================
-- 5. Carteiras (Wallets) - Essencial para o Tutor receber pagamentos
-- ====================================================================================
INSERT INTO wallets (id, tutor_id, balance_cents, currency, gateway_account_id, gateway_status, status, version, created_at, updated_at) VALUES
(gen_random_uuid(), '11111111-1111-1111-1111-111111111111', 0, 'BRL', 'acct_mocked_123', 'ACTIVE', 'ACTIVE', 0, NOW(), NOW()),
(gen_random_uuid(), '22222222-2222-2222-2222-222222222222', 0, 'BRL', 'acct_mocked_456', 'ACTIVE', 'ACTIVE', 0, NOW(), NOW())
ON CONFLICT DO NOTHING;

-- ====================================================================================
-- 6. Horários Disponíveis (Availability Slots)
-- Utilizando datas dinâmicas (Amanhã e Depois de Amanhã) para sempre aparecerem ativos
-- ====================================================================================
INSERT INTO availability_slots (id, tutor_id, start_time, end_time, is_booked, version) VALUES
(gen_random_uuid(), '11111111-1111-1111-1111-111111111111', CURRENT_DATE + INTERVAL '1 day' + INTERVAL '14 hours', CURRENT_DATE + INTERVAL '1 day' + INTERVAL '15 hours', false, 0),
(gen_random_uuid(), '11111111-1111-1111-1111-111111111111', CURRENT_DATE + INTERVAL '1 day' + INTERVAL '15 hours', CURRENT_DATE + INTERVAL '1 day' + INTERVAL '16 hours', false, 0),
(gen_random_uuid(), '22222222-2222-2222-2222-222222222222', CURRENT_DATE + INTERVAL '1 day' + INTERVAL '18 hours', CURRENT_DATE + INTERVAL '1 day' + INTERVAL '19 hours', false, 0),
(gen_random_uuid(), '22222222-2222-2222-2222-222222222222', CURRENT_DATE + INTERVAL '2 days' + INTERVAL '20 hours', CURRENT_DATE + INTERVAL '2 days' + INTERVAL '21 hours', false, 0)
ON CONFLICT DO NOTHING;