# Auditoria Flutter (`flutter_match_math`) × OpenAPI — relatório de referência

Documento de referência com os achados de uma análise do app **Flutter + Dio** contra o contrato OpenAPI do backend MathMatch. Base efetiva do cliente: `ApiConstants.baseUrl` (`--dart-define=API_BASE_URL=...`, padrão `https://api.mathmatch.com`) + paths `/api/v1/...`.

## Atualizações no backend após o relatório

- **`POST /api/v1/auth/refresh`** exposto no `AuthController`, alinhado ao `AuthService.refreshToken` e ao interceptor do app. Body aceita `refresh_token` (snake_case) ou `refreshToken` (`RefreshTokenRequest`).
- **`GET /api/v1/subjects`** adicionado (`SubjectController`), público, lista o catálogo ordenado por nome — substitui a lacuna usada por `subjects_remote_datasource.dart`.

Demais itens do relatório (ex.: `/api/v1/lessons`, `PATCH /students/me` morto no app, pageable, parse de `/auth/confirm`) seguem como débito de produto/front ou documentação Swagger.

---

## 1. Resumo executivo (original)

O app usa em geral os prefixos e recursos documentados (`/api/v1/auth/*`, tutores, bookings, mensagens, carteira, pagamentos, estudante). Havia quatro lacunas graves em relação ao contrato: `POST /api/v1/auth/refresh`, `GET /api/v1/subjects`, `GET /api/v1/lessons` e `DELETE /api/v1/lessons/{id}` — os dois primeiros foram endereçados no backend conforme acima. O `PATCH /api/v1/students/me` existia no datasource mas não no contrato; o fluxo que o chamaria (`studentProfileNotifierProvider`) não estava ligado a nenhuma tela. Há divergências parciais de query/body (pageable aninhado vs `page`/`size`, confirmação de e-mail como string vs parse como JSON, `search` na busca de tutores, `cpf` no PATCH de pagamentos do aluno). STOMP/WebSocket de chat não aparece no código; só REST para mensagens. A tela `AgendaScreen` (módulo lessons) não era alcançada por navegação. Papéis STUDENT e TUTOR compartilham o mesmo `MainShell`; diferenças são de conteúdo (Home) e itens de menu no perfil.

## 2. Tabela — Conformidade API

| Origem | Método | Path normalizado | Match OpenAPI? | Observação |
|--------|--------|------------------|----------------|------------|
| auth_remote_datasource.dart | POST | /api/v1/auth/login | sim | Body alinhado a LoginRequest. |
| auth_remote_datasource.dart | POST | /api/v1/auth/signup | sim | |
| auth_remote_datasource.dart | POST | /api/v1/auth/forgot-password | sim | Body `{email}`. |
| auth_remote_datasource.dart | POST | /api/v1/auth/reset-password | parcial | Envia `password` + `newPassword`; contrato exige `token` + `newPassword`. |
| auth_remote_datasource.dart | GET | /api/v1/auth/confirm?token= | parcial | OpenAPI: resposta string; cliente espera `Map` — risco de parse. |
| auth_interceptor.dart | POST | /api/v1/auth/refresh | **corrigido no backend** | Endpoint adicionado. |
| profile_remote_datasource.dart | GET/PUT | /api/v1/users/me | sim | |
| profile_remote_datasource.dart | GET/PUT | /api/v1/tutors/me | sim | |
| profile_remote_datasource.dart | PATCH | /api/v1/tutors/me/avatar | sim | multipart. |
| student_remote_datasource.dart | GET | /api/v1/students/me/dashboard | sim | |
| student_remote_datasource.dart | GET | /api/v1/students/me/subjects | sim | |
| student_remote_datasource.dart | GET/PATCH | /api/v1/students/me/profile | sim | |
| student_remote_datasource.dart | PATCH | /api/v1/students/me | não | Só no código; fluxo UI morto. |
| student_payments_remote_datasource.dart | GET/PATCH | /api/v1/students/me/payments | sim/parcial | PATCH com `cpf` fora do DTO documentado. |
| tutor_remote_datasource.dart | GET | /api/v1/tutors | parcial | Query `search` não listada no OpenAPI. |
| tutor_remote_datasource.dart | GET | /api/v1/tutors/{id}`, availability, featured, reviews | sim/parcial | Reviews/wallet: `page`/`size` vs pageable. |
| availability / booking / message / payment / wallet | diversos | /api/v1/... | ver relatório detalhado | |
| lessons_remote_datasource.dart | GET | /api/v1/bookings/upcoming | sim | |
| lessons_remote_datasource.dart | GET/DELETE | /api/v1/lessons* | não | Inexistente no contrato. |
| subjects_remote_datasource.dart | GET | /api/v1/subjects | **corrigido no backend** | Catálogo exposto. |

## 3. Navegação (trecho)

| Rota / tela | Perfis | Como se chega | Status |
|-------------|--------|---------------|--------|
| MainShell (4 abas) | autenticado | pós login | ok |
| AgendaScreen (lessons) | — | nenhum `Navigator` | morta / só import manual |

## 4. Próximos passos sugeridos (Flutter + contrato)

1. Validar interceptor com `POST /auth/refresh` e body `refresh_token`.
2. Alinhar módulo **lessons** a endpoints reais (ex. histórico/upcoming de bookings) ou implementar cancelamento no backend.
3. Remover ou redirecionar `PATCH /students/me` para `users/me` + `students/me/profile`.
4. Corrigir parse de `GET /auth/confirm`.
5. Alinhar pageable e parâmetro `search` com OpenAPI/backend.
6. Revisar `cpf` em `PATCH .../students/me/payments`.
7. Integrar ou remover `AgendaScreen`.

---

*Relatório consolidado a partir da análise do repositório Flutter; mantido aqui para alinhamento com o monólito MathMatch.*
