# Infraestrutura transversal (config)

Configurações Spring que afetam **segurança**, **tempo real**, **cache Redis**, **documentação API** e **execução assíncrona**. Complementa os diagramas por domínio em `auth-flow.md` e `chat-flow.md`.

## Segurança HTTP

- **`SecurityConfig`:** stateless, CSRF desligado, CORS com origens `http://localhost:*` e `https://*.mathmatch.com`, `EnableMethodSecurity` para `@PreAuthorize`.
- **Público (`permitAll`):** `/api/v1/auth/**`, `/api/v1/tutors/**`, `/api/v1/webhooks/**`, OpenAPI/Swagger.
- **Demais rotas:** autenticadas; respostas JSON para 401/403 via `RestAuthenticationEntryPoint` e `RestAccessDeniedHandler`.
- **`JwtAuthenticationFilter`:** extrai Bearer, popula `SecurityContext`; ignora prefixo de autenticação conforme regras do filtro (alinhado a `/api/v1/auth/**`).

## Rate limiting

- **`RateLimit` + `RateLimitInterceptor`:** anotações nos endpoints de auth (ex.: signup/login com janelas distintas).

## WebSocket / STOMP

- **`WebSocketConfig`:** broker, endpoints SockJS/STOMP, CORS do handshake.
- **`JwtChannelInterceptor`:** associa JWT à sessão STOMP (detalhes de uso em `chat-flow.md`).

## Redis

- **`RedisConfig`:** templates e conexão para cache e streams.
- **`RedisStreamConfig`:** beans do stream de notificações; tipicamente **fora do profile `test`**.

## Outros

- **`OpenApiConfig`:** Swagger / OpenAPI 3.
- **`WebMvcConfig`:** interceptors MVC (rate limit).
- **`AsyncConfig`:** executores para tarefas assíncronas.
- **`ApplicationConfig`:** beans compartilhados da aplicação (ex.: componentes de auth JWT não listados aqui em detalhe).

## Onde aprofundar

| Tema | Documento |
|------|-----------|
| JWT e fluxos de login | `auth-flow.md` |
| Mensagens em tempo real | `chat-flow.md` |
| Fila de e-mail | `notifications-flow.md` |
