# Auditoria de conformidade — Flutter (`flutter_match_math`) × OpenAPI MathMatch

Relatório de integração: código em `flutter_match_math/lib` (Flutter + Dio) cruzado com o contrato OpenAPI do backend. Base URL efetiva: `ApiConstants.baseUrl` (`--dart-define=API_BASE_URL=...`, padrão `https://api.mathmatch.com`) + paths relativos `/api/v1/...`.

**Nota:** Este documento reflete um snapshot da análise; após mudanças no app ou no OpenAPI, vale regerar a auditoria (ver [prompt-frontend-api-audit.md](prompt-frontend-api-audit.md)).

### Correções já aplicadas no backend (Sprint 1)

| Problema original | Resolução |
|-------------------|-----------|
| `POST /auth/refresh` "inexistente" | **Falso positivo** — endpoint já existia; adicionado `@Tag`/`@Operation` no SpringDoc para aparecer no Swagger |
| `GET /api/v1/subjects` "inexistente" | **Falso positivo** — `SubjectController` já existia; adicionado `@Tag`/`@Operation` |
| `GET /auth/confirm` retorna `String` | **Corrigido** — agora retorna `Map<String, String>` com `{"message": "..."}`, consistente com demais endpoints auth |
| Paginação `Pageable` como objeto no OpenAPI | **Corrigido** — `@ParameterObject` adicionado em `ReviewController` e `WalletController`; OpenAPI agora gera `page`/`size`/`sort` como query params |
| Controllers sem `@Tag` no Swagger | **Corrigido** — todos os 11 controllers anotados com `@Tag` para cobertura completa no OpenAPI |

---

## 1. Resumo executivo

O app usa em geral os prefixos e recursos documentados (`/api/v1/auth/*`, tutores, bookings, mensagens, carteira, pagamentos, estudante). Há **quatro lacunas graves** em relação ao contrato: **POST `/api/v1/auth/refresh`** (renovação de token no interceptor), **GET `/api/v1/subjects`**, **GET `/api/v1/lessons`** e **DELETE `/api/v1/lessons/{id}`** — nenhum desses paths aparece no OpenAPI analisado. O **PATCH `/api/v1/students/me`** existe no datasource mas não no contrato; o fluxo que o chamaria (`studentProfileNotifierProvider`) não está ligado a nenhuma tela.

Há **divergências parciais** de query/body (pageable aninhado vs `page`/`size`, confirmação de e-mail como string vs parse como JSON, `search` na busca de tutores, `cpf` no PATCH de pagamentos do aluno). **STOMP/WebSocket** de chat não aparece no código Flutter; só REST para mensagens. A tela **AgendaScreen** (módulo lessons) não é alcançada por navegação. Papéis STUDENT e TUTOR compartilham o mesmo MainShell; diferenças são de conteúdo (Home) e itens de menu no perfil — não há rotas órfãs críticas além de AgendaScreen e código morto de `updateMe`.

---

## 2. Tabela — Conformidade API

| Origem (arquivo / interceptor) | Método | Path normalizado | Match OpenAPI? | Observação |
|--------------------------------|--------|------------------|----------------|------------|
| auth_remote_datasource.dart | POST | `/api/v1/auth/login` | sim | Body alinhado a LoginRequest (campos opcionais no schema). |
| auth_remote_datasource.dart | POST | `/api/v1/auth/signup` | sim | |
| auth_remote_datasource.dart | POST | `/api/v1/auth/forgot-password` | sim | Body `{email}` compatível com object genérico. |
| auth_remote_datasource.dart | POST | `/api/v1/auth/reset-password` | parcial | Envia `password` + `newPassword`; contrato exige `token` + `newPassword`. Campo extra pode ser ignorado pelo backend. |
| auth_remote_datasource.dart | GET | `/api/v1/auth/confirm?token=` | parcial | OpenAPI: resposta string; cliente espera `Map` com `message` — risco de falha de parse. |
| auth_interceptor.dart | POST | `/api/v1/auth/refresh` | **não** | Endpoint inexistente no contrato. Refresh silencioso pode falhar sempre (401 em cascata). |
| profile_remote_datasource.dart | GET | `/api/v1/users/me` | sim | Comentário em `api_constants.dart` (“sem GET”) pode estar desatualizado face ao OpenAPI. |
| profile_remote_datasource.dart | PUT | `/api/v1/users/me` | sim | |
| profile_remote_datasource.dart | GET | `/api/v1/tutors/me` | sim | |
| profile_remote_datasource.dart | PUT | `/api/v1/tutors/me` | sim | |
| profile_remote_datasource.dart | PATCH | `/api/v1/tutors/me/avatar` | sim | multipart/form-data com file. |
| student_remote_datasource.dart | GET | `/api/v1/students/me/dashboard` | sim | |
| student_remote_datasource.dart | GET | `/api/v1/students/me/subjects` | sim | Aceita lista ou `{subjects: [...]}`. |
| student_remote_datasource.dart | GET | `/api/v1/students/me/profile` | sim | |
| student_remote_datasource.dart | PATCH | `/api/v1/students/me/profile` | sim | |
| student_remote_datasource.dart | PATCH | `/api/v1/students/me` | **não** | Não documentado. Só no código; fluxo UI não referencia `studentProfileNotifierProvider` (código efetivamente morto). |
| student_payments_remote_datasource.dart | GET | `/api/v1/students/me/payments` | sim | Query `limit` opcional não enviada (default servidor 50). |
| student_payments_remote_datasource.dart | PATCH | `/api/v1/students/me/payments` | parcial | Envia `cpf`; schema `UpdateStudentPaymentsRequestDTO` só cita `preferredMethod`. |
| tutor_remote_datasource.dart | GET | `/api/v1/tutors` | parcial | Query `search` não listada no OpenAPI (`subject`, `maxPrice`, `page`, `size`). |
| tutor_remote_datasource.dart | GET | `/api/v1/tutors/{id}` | sim | |
| tutor_remote_datasource.dart | GET | `/api/v1/tutors/{tutorId}/availability` | sim | |
| tutor_remote_datasource.dart | GET | `/api/v1/tutors/featured` | sim | |
| tutor_remote_datasource.dart | GET | `/api/v1/reviews/tutor/{tutorId}` | parcial | OpenAPI exige query pageable (objeto); app manda `page` e `size` — depende do binding Spring. |
| availability_remote_datasource.dart | GET | `/api/v1/tutors/me/availability` | sim | |
| availability_remote_datasource.dart | POST | `/api/v1/tutors/me/availability` | sim | |
| availability_remote_datasource.dart | DELETE | `/api/v1/tutors/me/availability/{slotId}` | sim | |
| booking_remote_datasource.dart | GET | `/api/v1/bookings/student/history` | sim | |
| booking_remote_datasource.dart | GET | `/api/v1/bookings/tutor/history` | sim | |
| booking_remote_datasource.dart | GET | `/api/v1/bookings/{id}/join` | sim | |
| booking_remote_datasource.dart | POST | `/api/v1/bookings` | sim | |
| booking_remote_datasource.dart | POST | `/api/v1/reviews` | sim | |
| lessons_remote_datasource.dart | GET | `/api/v1/bookings/upcoming` | sim | |
| lessons_remote_datasource.dart | GET | `/api/v1/lessons` | **não** | Inexistente no contrato. |
| lessons_remote_datasource.dart | DELETE | `/api/v1/lessons/{id}` | **não** | Inexistente no contrato. |
| subjects_remote_datasource.dart | GET | `/api/v1/subjects` | **não** | Inexistente no contrato. Para matérias do aluno existe GET `/api/v1/students/me/subjects`. |
| wallet_remote_datasource.dart | GET | `/api/v1/wallet` | sim | |
| wallet_remote_datasource.dart | GET | `/api/v1/wallet/history` | parcial | OpenAPI: query obrigatória pageable (objeto); app usa `page` e `size` soltos. |
| wallet_remote_datasource.dart | POST | `/api/v1/wallet/bank-account` | sim | |
| wallet_remote_datasource.dart | POST | `/api/v1/wallet/withdraw` | sim | |
| payment_remote_datasource.dart | POST | `/api/v1/payments` | parcial | Pode enviar `amountCents` extra (não no schema); `method` default PIX ok. |
| payment_remote_datasource.dart | POST | `/api/v1/payments/{paymentId}/reconcile` | sim | |
| message_remote_datasource.dart | GET | `/api/v1/messages/{recipientId}` | sim | |
| message_remote_datasource.dart | POST | `/api/v1/messages` | sim | Alinhado a ChatMessageDTO. |
| message_remote_datasource.dart | PUT | `/api/v1/messages/{senderId}/read` | sim | |

---

## 3. Problemas (numerados)

1. **Crítico —** `POST /api/v1/auth/refresh` usado sem existir no OpenAPI (`auth_interceptor.dart`). Renovação de sessão pode quebrar; risco alto de logout em massa ou 401. **Ação:** documentar/implementar o endpoint no backend ou remover refresh e alinhar estratégia de token (ex.: só access longo + re-login).

2. **Crítico —** `GET /api/v1/subjects` e `GET`/`DELETE /api/v1/lessons*` (`subjects_remote_datasource.dart`, `lessons_remote_datasource.dart`). **Ação:** corrigir URLs para o que o contrato expõe (ex.: catálogo de matérias via path documentado ou `students/me/subjects` onde fizer sentido) ou adicionar esses paths ao OpenAPI/backend.

3. **Crítico —** `PATCH /api/v1/students/me` no datasource sem operação correspondente no OpenAPI (`student_remote_datasource.updateMe`). **Ação:** usar `PUT /api/v1/users/me` para nome/telefone e `PATCH /api/v1/students/me/profile` para série/interesses, ou expor o endpoint no backend; remover código morto do notifier não utilizado.

4. **Médio —** Confirmação de e-mail: `GET /api/v1/auth/confirm` retorna string no OpenAPI, mas o cliente faz `get<Map<String, dynamic>>` (`auth_remote_datasource.dart`). **Ação:** alinhar parse (aceitar String ou texto puro).

5. **Médio —** Paginação “pageable” em `GET /api/v1/wallet/history` e `GET /api/v1/reviews/tutor/{tutorId}`: contrato marca pageable obrigatório; o app envia `page`/`size`. **Ação:** confirmar com backend se aceita estilo Spring Data na query; se não, enviar objeto conforme spec ou ajustar o OpenAPI para refletir a API real.

6. **Médio —** Busca de tutores com `search`: não documentado em `GET /api/v1/tutors`. **Ação:** remover parâmetro se não suportado ou documentar no OpenAPI.

7. **Médio —** `PATCH .../students/me/payments` com `cpf`: não está no DTO do OpenAPI. **Ação:** alinhar DTO no backend/Swagger ou parar de enviar `cpf` neste PATCH e usar fluxo documentado (ex.: `PUT /api/v1/users/me` se CPF for campo de usuário — hoje `UserResponseDTO` tem `cpf` mas `UpdateUserRequestDTO` pode não permitir atualização).

8. **Baixo —** Comentários/desalinhamento em `api_constants.dart` (ex.: “sem GET /users/me”) vs OpenAPI real. **Ação:** atualizar comentários.

9. **Baixo —** Segurança por papel: o contrato declara `bearerAuth` global; rotas como signup/login costumam ser anônimas na prática — possível 401/403 em paths corretos se JWT ou role estiver errado (ex.: tutor chamando `students/me/*`). O app não bloqueia abas por role no shell; depende do backend.

---

## 4. Navegação

O app usa `MaterialApp` com `home: AppLaunchGate`, `MaterialPageRoute` empilhado e poucas rotas nomeadas (`AppRoutes.confirmEmail`, reset via `onGenerateRoute`). Não há go_router.

| Rota / tela | Perfis | Como se chega | Status |
|-------------|--------|---------------|--------|
| AppLaunchGate | todos | home | ok |
| OnboardingScreen | não autenticado | primeira abertura | ok |
| LoginScreen / RegisterScreen / ForgotPasswordScreen | não autenticado | onboarding, links no login | ok |
| ResetPasswordScreen | não autenticado | URL/hash ou onGenerateRoute | ok |
| ConfirmEmailScreen | não autenticado | `pushNamed(AppRoutes.confirmEmail)` (manual/deep link) | ok; só por nome/rota, não pelo menu |
| MainShell (4 abas) | autenticado | após login/signup | ok |
| HomeScreen | STUDENT / TUTOR | aba Início | ok; conteúdo muda por papel |
| TutorCatalogScreen | ambos | aba Explorar | ok; depende de GET `/subjects` (fora do OpenAPI) |
| TutorDetailScreen | ambos | catálogo / home | ok |
| PixCheckoutScreen | fluxo pagamento | TutorDetailScreen | ok |
| BookingsDashboardScreen | ambos | aba Agenda | ok |
| ChatScreen | ambos | card de aula → chat | ok |
| VideoLobbyScreen | ambos | entrar na aula | ok (placeholder UI) |
| ProfilePlaceholderScreen | ambos | aba Perfil | ok |
| EditProfileScreen | TUTOR | perfil → editar | ok |
| EditStudentProfileScreen | STUDENT | perfil → editar | ok |
| PaymentMethodsScreen | ambos (item “Pagamentos”) | perfil | ok |
| WalletScreen | TUTOR | perfil → Carteira | ok |
| TutorAvailabilityScreen | TUTOR | perfil → Disponibilidade | ok |
| AgendaScreen (lessons/...) | — | nenhum `Navigator` no projeto | morta / só se importada manualmente |
| AuthScreen | — | wrapper → LoginScreen | ok |

Estudante: não há link para carteira/disponibilidade de tutor (correto). Tutor: vê carteira e disponibilidade no perfil; compartilha Explorar e Agenda com aluno (avaliar se é desejável do ponto de vista de produto).

---

## 5. WebSocket / STOMP

**Não aplicável** no estado atual do código analisado: mensagens usam apenas REST (`message_remote_datasource.dart`). A sala de vídeo menciona LiveKit/WebRTC futura; credenciais vêm de `GET /api/v1/bookings/{id}/join` (REST). Nada a comparar com `paths` do OpenAPI para STOMP.

---

## 6. OpenAPI não usado pelo app (candidatos)

Com base em busca no `lib/`:

- `POST /api/v1/webhooks/payment` — esperado só no gateway/backend.
- `GET /api/v1/bookings/student` e `GET /api/v1/bookings/tutor` — o app usa `.../student/history` e `.../tutor/history` em vez desses GET “flat”.
- `GET /api/v1/files/{fileName}` — sem chamadas no frontend analisado.

---

## 7. Próximos passos (ordenados)

1. Resolver refresh: alinhar `POST /auth/refresh` com o backend ou ajustar o interceptor para a estratégia real de tokens.
2. Substituir ou documentar `GET /api/v1/subjects` e `/api/v1/lessons` (catálogo de matérias e lista/cancelamento de aulas).
3. Remover ou redirecionar `PATCH /students/me` para endpoints documentados (`users/me` + `students/me/profile`).
4. Corrigir parse de `GET /auth/confirm` para o tipo real da resposta.
5. Validar com o time backend query params `page`/`size` vs `pageable` e o parâmetro `search` em `/tutors`.
6. Revisar envio de `cpf` em `PATCH /students/me/payments` vs contrato.
7. Decidir sobre **AgendaScreen**: integrar na navegação com APIs corretas ou remover módulo morto.
8. *(Opcional)* Expor no app `GET /bookings/student` e `GET /bookings/tutor` se forem a fonte oficial de listas simples (hoje o histórico composto cobre o caso).

---

---

## 8. Ações pendentes no frontend (Flutter)

Abaixo as tarefas que devem ser executadas no repositório `flutter_match_math`. Ordenadas por sprint/prioridade.

### Sprint 1 — Alinhamento com correções do backend

| # | Arquivo (estimado) | Ação |
|---|--------------------|------|
| 1.5 | `auth_remote_datasource.dart` | `confirm()` agora recebe JSON `{"message": "..."}` — manter o parse como `Map<String, dynamic>` (backend foi corrigido) |
| 1.6 | `tutor_remote_datasource.dart` | Trocar query param `search` por `subject` (é o que `TutorController.search()` aceita no backend) |

### Sprint 2 — Limpeza de código morto e DTOs

| # | Arquivo (estimado) | Ação |
|---|--------------------|------|
| 2.1 | `student_remote_datasource.dart`, provider | Remover `PATCH /api/v1/students/me` (sem sufixo) e o `studentProfileNotifierProvider` não referenciado por nenhuma tela |
| 2.2 | Módulo `lessons/` | Remover `AgendaScreen`, `lessons_remote_datasource.dart` (GET/DELETE `/api/v1/lessons`) ou refatorar para usar endpoints de bookings |
| 2.3 | `student_payments_remote_datasource.dart` | Remover envio de `cpf` no PATCH `/students/me/payments` — o DTO backend só aceita `preferredMethod` |
| 2.4 | `auth_remote_datasource.dart` | Garantir que `resetPassword()` envia `token` + `newPassword` (campos do `ResetPasswordRequestDTO` no backend), não `password` + `newPassword` |
| 2.5 | `api_constants.dart` | Atualizar comentários desatualizados (ex.: "sem GET /users/me" — o endpoint existe) |
| 2.6 | `*_test.dart` | Escrever/atualizar testes unitários para os datasources corrigidos |

### Sprint 3 — Polimento

| # | Arquivo (estimado) | Ação |
|---|--------------------|------|
| 3.1 | Módulo `lessons/` / produto | Decidir se `AgendaScreen` será reintegrada usando APIs de bookings ou removida permanentemente |
| 3.2 | Produto | Avaliar uso de `GET /bookings/student` e `GET /bookings/tutor` (endpoints "flat") no app |
| 3.3 | `MainShell` widget | Ocultar itens de menu por papel (tutor não vê opções de aluno e vice-versa) |
| 3.5 | — | Regerar auditoria final e validar zero gaps |

---

*Documento gerado a partir do relatório de auditoria Flutter × OpenAPI; manter sincronizado com evoluções do app e da API.*
