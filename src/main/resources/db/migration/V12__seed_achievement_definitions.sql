-- Seed inicial de conquistas (catálogo)
-- Obs: critérios avaliados pelo motor: LESSONS_COMPLETED e HOURS_STUDIED

INSERT INTO achievement_definitions (id, code, name, description, criteria_type, threshold, active)
VALUES
  (uuid_generate_v4(), 'FIRST_LESSON', 'Primeira Aula', 'Conclua sua primeira aula.', 'LESSONS_COMPLETED', 1, TRUE),
  (uuid_generate_v4(), 'FIVE_LESSONS', '5 Aulas Concluídas', 'Conclua 5 aulas.', 'LESSONS_COMPLETED', 5, TRUE),
  (uuid_generate_v4(), 'TEN_LESSONS', '10 Aulas Concluídas', 'Conclua 10 aulas.', 'LESSONS_COMPLETED', 10, TRUE),
  (uuid_generate_v4(), 'TEN_HOURS', '10 Horas de Estudo', 'Complete 10 horas de estudo em aulas.', 'HOURS_STUDIED', 10, TRUE),
  (uuid_generate_v4(), 'FIFTY_HOURS', '50 Horas de Estudo', 'Complete 50 horas de estudo em aulas.', 'HOURS_STUDIED', 50, TRUE)
ON CONFLICT (code) DO NOTHING;

