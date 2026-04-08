# Prompt: correções de conformidade no frontend Flutter (MathMatch)

Copie o bloco abaixo inteiro e cole no chat do projeto frontend (`flutter_match_math`).

---

## INÍCIO DO PROMPT

Você é um Staff Engineer Flutter/Dart. O time de backend acabou de entregar uma auditoria cruzada entre o código do nosso app Flutter e o contrato OpenAPI real do backend Spring Boot. Várias correções já foram aplicadas no backend; agora é a vez do frontend se alinhar.

Analise o projeto inteiro (`lib/`) e execute **todas** as tarefas abaixo, na ordem indicada. Para cada tarefa, mostre o diff ou o código corrigido. Não pule nenhuma.

---

### Contexto: o que o backend já corrigiu


| Ponto                                                | Status no backend                                                                                                                                                                                                                                                                                                                                             |
| ---------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `POST /api/v1/auth/refresh`                          | **Sempre existiu** (`AuthController.refresh`). Apenas não aparecia no Swagger por falta de `@Tag`/`@Operation`. Agora aparece. O endpoint aceita `{"refresh_token": "..."}` (alias `refreshToken`) e retorna `AuthResponse` com `access_token`, `refresh_token`, `userId`, `name`, `role`. **Nenhuma mudança de contrato; o interceptor do app já funciona.** |
| `GET /api/v1/subjects`                               | **Sempre existiu** (`SubjectController`). Público, retorna `List<{id: UUID, name: String}>` ordenado A-Z. **Nenhuma mudança necessária no front para este endpoint.**                                                                                                                                                                                         |
| `GET /api/v1/auth/confirm?token=`                    | **Mudou**: antes retornava `String` pura. Agora retorna `{"message": "..."}` (`Map<String, String>`), igual ao padrão de `forgot-password` e `reset-password`. **O app que já fazia `get<Map>` agora está correto.**                                                                                                                                          |
| Paginação (`Pageable`) no OpenAPI                    | Backend adicionou `@ParameterObject`; o Swagger agora documenta `page`, `size`, `sort` como query params individuais. **O app que já envia `?page=0&size=10` está correto.**                                                                                                                                                                                  |
| Parâmetro de busca em `GET /api/v1/tutors`           | O backend aceita `subject` e `maxPrice`, **NÃO aceita `search`**. O param `search` é silenciosamente ignorado. **O front PRECISA corrigir.**                                                                                                                                                                                                                  |
| `PATCH /api/v1/students/me/payments`                 | Backend aceita **somente** `{"preferredMethod": "PIX"}`. O campo `cpf` é ignorado pelo Jackson. **O front deve parar de enviar `cpf` neste endpoint.**                                                                                                                                                                                                        |
| `POST /api/v1/auth/reset-password`                   | Backend espera `{"token": "...", "newPassword": "..."}`. **Se o front envia `password` em vez de `token`, está errado.**                                                                                                                                                                                                                                      |
| `GET /api/v1/lessons`, `DELETE /api/v1/lessons/{id}` | **NÃO EXISTEM** no backend. O conceito de "aula" é representado por `Booking`.                                                                                                                                                                                                                                                                                |
| `PATCH /api/v1/students/me` (sem sufixo)             | **NÃO EXISTE** no backend. O controller mapeia `/students/me/profile`, `/me/dashboard`, `/me/subjects`, `/me/payments`.                                                                                                                                                                                                                                       |


---

### Sprint 1 — Alinhamento com backend (prioridade CRÍTICA)

**Tarefa 1.1** — `tutor_remote_datasource.dart`: Na busca de tutores (`GET /api/v1/tutors`), trocar o query param `search` por `subject`. O backend (`TutorController.search()`) aceita `subject` (String, filtro por nome da matéria) e `maxPrice` (Integer, filtro por preço máximo em centavos), além de `page` e `size`.

**Tarefa 1.2** — `auth_remote_datasource.dart` / `confirm()`: Confirmar que o parse já usa `Map<String, dynamic>`. Se sim, não precisa mudar nada (o backend agora retorna JSON). Se ainda faz `get<String>`, trocar para `get<Map<String, dynamic>>` e ler `response.data['message']`.

---

### Sprint 2 — Limpeza de código morto e DTOs (prioridade MÉDIA)

**Tarefa 2.1** — `student_remote_datasource.dart`: Localizar e **remover** o método que faz `PATCH /api/v1/students/me` (sem sufixo `/profile`). Esse endpoint não existe no backend. Remover também qualquer provider/notifier (`studentProfileNotifierProvider` ou similar) que referencia esse método, se não for usado por nenhuma tela.

**Tarefa 2.2** — Módulo `lessons/`: Os endpoints `GET /api/v1/lessons` e `DELETE /api/v1/lessons/{id}` não existem no backend. Duas opções (escolha a que fizer mais sentido para o estado atual do código):

- **Opção A (recomendada):** Remover o módulo `lessons/` inteiro (`AgendaScreen`, `lessons_remote_datasource.dart`, models, providers associados). A `AgendaScreen` não é navegável (nenhum `Navigator.push` aponta para ela).
- **Opção B:** Refatorar `lessons_remote_datasource.dart` para usar endpoints de bookings existentes: `GET /api/v1/bookings/student/history` retorna `{upcoming: [...], past: [...]}`, e `GET /api/v1/bookings/upcoming?limit=N` retorna próximas aulas. Para cancelamento, verificar se existe lógica de mudança de status no booking.

**Tarefa 2.3** — `student_payments_remote_datasource.dart`: No `PATCH /api/v1/students/me/payments`, remover o campo `cpf` do body. O DTO do backend (`UpdateStudentPaymentsRequestDTO`) aceita **somente** `preferredMethod` (enum: `PIX`, `CREDIT_CARD`, etc.). Se a tela precisa exibir o CPF do aluno, ele vem do `GET /api/v1/users/me` (campo `cpf` no `UserResponseDTO`); se precisa ser editável, usar `PUT /api/v1/users/me` (hoje aceita `name` + `phone`; CPF como campo editável teria que ser pedido ao backend).

**Tarefa 2.4** — `auth_remote_datasource.dart` / `resetPassword()`: Validar que o body enviado contém `token` e `newPassword` — são os campos do `ResetPasswordRequestDTO` do backend. Se o código envia `password` em vez de `token`, corrigir. O `token` é o UUID extraído da URL de reset (`/reset-password?token=xxx`).

**Tarefa 2.5** — `api_constants.dart`: Atualizar comentários desatualizados. Por exemplo, se há um comentário dizendo "sem GET /users/me", remover/corrigir — o endpoint existe e funciona.

**Tarefa 2.6** — Testes: Para cada datasource corrigido acima, atualizar ou criar testes unitários que validem o método HTTP, path e body corretos.

---

### Sprint 3 — Polimento (prioridade BAIXA)

**Tarefa 3.1** — `MainShell` / navegação por papel: O backend protege rotas com `@PreAuthorize` (`ROLE_STUDENT` / `ROLE_TUTOR`), então um tutor que acessa `students/me/`* recebe 403. Mas para UX, o ideal é **ocultar** itens de menu que não se aplicam ao papel do usuário logado:

- Estudante: não deve ver "Carteira" nem "Disponibilidade" (são de tutor).
- Tutor: pode compartilhar Explorar e Agenda com aluno, mas avaliar se faz sentido do ponto de vista de produto.

**Tarefa 3.2** — Decidir sobre `AgendaScreen`: se na Sprint 2 optou pela Opção B (refatorar), integrar na navegação do `MainShell` ou de outra forma acessível. Se optou pela Opção A (remover), garantir que não ficaram imports órfãos.

---

### Referência rápida: endpoints do backend

**Auth** (público, sem JWT):

- `POST /api/v1/auth/signup` — cadastro + tokens
- `POST /api/v1/auth/login` — login + tokens
- `POST /api/v1/auth/refresh` — renova access token via refresh token
- `GET /api/v1/auth/confirm?token=` — confirma e-mail (retorna `{"message": "..."}`)
- `POST /api/v1/auth/forgot-password` — body `{"email": "..."}`
- `POST /api/v1/auth/reset-password` — body `{"token": "...", "newPassword": "..."}`

**Users** (JWT obrigatório):

- `GET /api/v1/users/me` — dados básicos do usuário
- `PUT /api/v1/users/me` — atualiza `name` + `phone`

**Tutors** (público para catálogo; JWT+TUTOR para /me):

- `GET /api/v1/tutors?subject=&maxPrice=&page=&size=` — busca paginada
- `GET /api/v1/tutors/{id}` — perfil público
- `GET /api/v1/tutors/featured?limit=` — destaques
- `GET /api/v1/tutors/{tutorId}/availability` — slots públicos
- `GET /api/v1/tutors/me` — perfil do tutor logado
- `PUT /api/v1/tutors/me` — atualiza perfil
- `PATCH /api/v1/tutors/me/avatar` — upload multipart
- `GET /api/v1/tutors/me/availability` — meus slots
- `POST /api/v1/tutors/me/availability` — cria slot
- `DELETE /api/v1/tutors/me/availability/{slotId}` — remove slot

**Subjects** (público):

- `GET /api/v1/subjects` — catálogo completo `[{id, name}, ...]`

**Students** (JWT+STUDENT):

- `GET /api/v1/students/me/dashboard` — stats, conquistas, tutores recomendados
- `GET /api/v1/students/me/subjects` — matérias de interesse
- `GET /api/v1/students/me/profile` — série + matérias
- `PATCH /api/v1/students/me/profile` — atualiza série e/ou matérias
- `GET /api/v1/students/me/payments?limit=` — histórico + preferência
- `PATCH /api/v1/students/me/payments` — body `{"preferredMethod": "PIX"}`

**Bookings** (JWT; roles variam):

- `POST /api/v1/bookings` — STUDENT cria reserva
- `GET /api/v1/bookings/student` — lista flat do aluno
- `GET /api/v1/bookings/upcoming?limit=` — próximas aulas STUDENT
- `GET /api/v1/bookings/student/history` — `{upcoming: [], past: []}`
- `GET /api/v1/bookings/tutor` — lista flat do tutor
- `GET /api/v1/bookings/tutor/history` — `{upcoming: [], past: []}`
- `GET /api/v1/bookings/{id}/join` — credenciais da sala de vídeo

**Reviews** (JWT):

- `POST /api/v1/reviews` — STUDENT cria avaliação
- `GET /api/v1/reviews/tutor/{tutorId}?page=&size=` — paginado

**Wallet** (JWT+TUTOR):

- `GET /api/v1/wallet` — resumo
- `GET /api/v1/wallet/history?page=&size=` — extrato paginado
- `POST /api/v1/wallet/bank-account` — cadastra PIX
- `POST /api/v1/wallet/withdraw` — solicita saque

**Payments** (JWT):

- `POST /api/v1/payments` — STUDENT inicia cobrança
- `POST /api/v1/payments/{paymentId}/reconcile` — ADMIN

**Messages** (JWT):

- `GET /api/v1/messages/{recipientId}` — histórico paginado
- `POST /api/v1/messages` — envia mensagem
- `PUT /api/v1/messages/{senderId}/read` — marca como lidas

**Files** (JWT):

- `GET /api/v1/files/{fileName}` — download inline

**Webhooks** (público, uso do gateway):

- `POST /api/v1/webhooks/payment` — callback Asaas

---

**INSTRUÇÃO FINAL:** Execute as tarefas 1.1 a 3.2 na ordem, mostrando o código alterado para cada uma. Se encontrar código morto adicional durante a análise, sinalize e remova. Ao final, confirme que não restam chamadas a endpoints inexistentes no backend.

## FIM DO PROMPT

