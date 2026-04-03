# Domínio: Aluno (Student)

Área voltada ao **perfil pedagógico do aluno** (série, interesse em matérias), **dashboard** com estatísticas e conquistas, **recomendações** de tutores em destaque e **preferências/histórico de pagamentos**. Complementa o módulo **User** (identidade global: nome, e-mail, telefone em `/api/v1/users/me`).

## Endpoints (`/api/v1/students/me`)

| Método | Caminho | Papel | Descrição |
|--------|---------|-------|-----------|
| GET | `/dashboard` | `STUDENT` | Nome, série, stats (aulas concluídas, horas), conquistas, tutores recomendados |
| GET | `/subjects` | `STUDENT` | Lista nomes das matérias de interesse persistidas no perfil |
| GET | `/profile` | `STUDENT` | Lê série e matérias de interesse |
| PATCH | `/profile` | `STUDENT` | Atualiza série e/ou matérias (nomes devem existir no catálogo `subjects`) |
| GET | `/payments` | `STUDENT` | CPF do usuário, método preferido e histórico recente de pagamentos (`limit` 1–100, default 50) |
| PATCH | `/payments` | `STUDENT` | Atualiza método de pagamento preferido no perfil |

- **Controller:** `modules.student.controller.StudentController`
- **Serviços:** `StudentDashboardService` (dashboard, perfil, matérias), `StudentPaymentsService` (pagamentos)
- **Persistência:** `StudentProfileRepository` → `student_profiles`, join `student_subjects_interest`; `BookingRepository`, `TutorProfileRepository`, `SubjectRepository`, `GamificationService`, `PaymentRepository`

## Regras e métricas

- **Perfil:** criado sob demanda (`getOrCreateProfile`) na primeira chamada aos endpoints acima; PK = `user_id` (1:1 com `users`).
- **Stats no dashboard:** alinhadas à gamificação — contagens consideram reservas **CONFIRMADAS** com **fim da aula no passado** (mesma base usada em `BookingRepository` para aulas concluídas).
- **Matérias no PATCH:** se algum nome não existir em `Subject`, resposta **400** com mensagem explícita.
- **Tutores recomendados:** até 6 registros via `TutorProfileRepository.findFeatured` (detalhe de “featured” na camada de dados/tutor).

## Relação com outros módulos

- **Gamificação:** lista de conquistas no dashboard vem de `GamificationService.getStudentAchievements` (concessão em job; ver `gamification-flow.md`).
- **Pagamentos:** histórico agrega dados de `PaymentRepository`; preferência fica em `StudentProfile.preferredPaymentMethod`.

## Diagrama: dashboard do aluno

```mermaid
sequenceDiagram
    participant Client
    participant StudentController
    participant Dashboard as StudentDashboardService
    participant ProfileRepo as StudentProfileRepository
    participant BookingRepo as BookingRepository
    participant Gamification as GamificationService
    participant TutorRepo as TutorProfileRepository

    Client->>StudentController: GET /api/v1/students/me/dashboard + JWT
    StudentController->>Dashboard: getOrCreateProfile + getMyDashboard
    Dashboard->>ProfileRepo: findById / save (se novo)
    Dashboard->>BookingRepo: countCompletedLessons / sumCompletedHours
    Dashboard->>Gamification: getStudentAchievements
    Dashboard->>TutorRepo: findFeatured (0..5)
    Dashboard-->>StudentController: StudentDashboardResponseDTO
    StudentController-->>Client: 200
```
