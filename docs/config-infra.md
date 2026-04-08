# Infraestrutura transversal (config)

Configurações Spring que afetam **segurança**, **tempo real**, **cache Redis**, **observabilidade**, **resiliência** e **execução assíncrona**. Complementa os diagramas por domínio em `auth-flow.md` e `chat-flow.md`.

---

## Segurança HTTP

- `**SecurityConfig`:** stateless, CSRF desligado, CORS com origens `http://localhost:*` e `https://*.mathmatch.com`, `EnableMethodSecurity` para `@PreAuthorize`.
- **Público (`permitAll`):** `/api/v1/auth/`**, `/api/v1/tutors/**`, `/api/v1/webhooks/**`, `/api/v1/files/**`, `/actuator/health`, `/actuator/info`, OpenAPI/Swagger.
- **Admin (`hasRole('ADMIN')`):** `/api/v1/admin/`**.
- **Demais rotas:** autenticadas; respostas JSON para 401/403 via `RestAuthenticationEntryPoint` e `RestAccessDeniedHandler`.
- `**JwtAuthenticationFilter`:** extrai Bearer, popula `SecurityContext`; ignora prefixo `/api/v1/auth/`**. Em caso de token inválido/expirado, retorna `**ErrorResponse` JSON** com status 401 (antes da auditoria de robustez, retornava body vazio).

## Rate limiting

- `**RateLimit` + `RateLimitInterceptor`:** anotações nos endpoints sensíveis (signup, login, upload de certificados, etc.) com janelas configuráveis por endpoint.
- **Identificação do cliente:** usa `request.getRemoteAddr()` diretamente, ignorando headers `X-Forwarded-For` que podem ser falsificados por atacantes. Se a aplicação operar atrás de proxy reverso confiável, configurar `server.tomcat.remoteip.internal-proxies` para que o Tomcat resolva o IP real antes do `getRemoteAddr()`.
- **Formato de erro:** resposta 429 agora usa `ErrorResponse` JSON padronizado (antes da auditoria, retornava `{"error": "..."}` avulso).

## WebSocket / STOMP

- `**WebSocketConfig`:** broker simples (`/topic`, `/queue`), endpoint SockJS/STOMP em `/ws`, prefixo de destino `/app`, prefixo de usuário `/user`.
- **CORS do handshake:** restrito a `http://localhost:`* e `https://*.mathmatch.com` (antes da auditoria de robustez, aceitava qualquer origem com `*`, expondo risco de Cross-Site WebSocket Hijacking).
- `**JwtChannelInterceptor`:** associa JWT à sessão STOMP no frame `CONNECT` (detalhes de uso em `chat-flow.md`).

## Observabilidade (Actuator)

A aplicação expõe endpoints de monitoramento via **Spring Boot Actuator** (`spring-boot-starter-actuator`):


| Endpoint           | Acesso  | Função                                              |
| ------------------ | ------- | --------------------------------------------------- |
| `/actuator/health` | Público | Readiness/liveness para load balancers e Kubernetes |
| `/actuator/info`   | Público | Metadados da aplicação                              |


Configuração em `application.yml`:

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,info
  endpoint:
    health:
      show-details: when-authorized
```

Detalhes de saúde (conexão com banco, Redis, disco) são exibidos apenas para usuários autenticados com permissão. Endpoints adicionais (ex.: `prometheus`, `metrics`) podem ser habilitados conforme necessidade de observabilidade.

## Graceful Shutdown

A aplicação encerra de forma controlada, permitindo que requisições HTTP em andamento, consumers Redis e tasks assíncronas finalizem antes do processo morrer:

```yaml
server:
  shutdown: graceful

spring:
  lifecycle:
    timeout-per-shutdown-phase: 30s
```

Ao receber sinal de parada (SIGTERM), o Tomcat para de aceitar novas conexões e aguarda até 30 segundos para que as existentes concluam. O `StreamMessageListenerContainer` do Redis e o `ThreadPoolTaskExecutor` seguem o mesmo ciclo de vida gerenciado pelo Spring.

## Validação de configuração no startup

Propriedades obrigatórias de integrações externas são validadas **antes** da aplicação aceitar tráfego, usando `@ConfigurationProperties` + `@Validated` com constraints Jakarta:


| Classe              | Prefixo                    | Campos validados                                                                                   |
| ------------------- | -------------------------- | -------------------------------------------------------------------------------------------------- |
| `JwtProperties`     | `application.security.jwt` | `secretKey` (NotBlank), `expiration` (Positive), `refreshToken` (Positive)                         |
| `PaymentProperties` | `application.payment`      | `platformFeePercentage` (Positive); pelo menos um de `webhookAccessToken` ou `webhookSecret` (`@AssertTrue`) |
| `AsaasProperties`   | `asaas.api`                | `url` (NotBlank), `key` (NotBlank)                                                                 |
| `MeetingProperties` | `application.meeting`      | `providerUrl`, `roomPrefix`, `livekit.url`, `livekit.apiKey`, `livekit.apiSecret` (todos NotBlank) |


Se qualquer propriedade estiver ausente ou inválida, o Spring **recusa iniciar** e imprime a causa no log. Isso evita falhas silenciosas em runtime (ex.: NPE ao assinar JWT, erro criptográfico em webhook).

**Perfil `prod`:** `ProductionSecretsValidator` valida JWT com tamanho mínimo e presença de `webhook-access-token` e/ou `webhook-secret` antes de aceitar tráfego.

**Webhooks Asaas:** o mecanismo documentado é o header `asaas-access-token` (propriedade `application.payment.webhook-access-token`). Se `webhook-secret` estiver definido, o corpo é validado com HMAC-SHA256 no header `asaas-request-signature` (hex, comparação case-insensitive). Ambos podem ser usados em conjunto.

**Proxy reverso:** `server.forward-headers-strategy: framework` está em `application-dev.yml`, `application-hom.yml` e `application-prod.yml` para que `Forwarded` / `X-Forwarded-*` alimentem URLs e, com Tomcat, o IP visto pelo rate limit quando o proxy estiver configurado corretamente.

**Notificações (Redis Streams):** após 3 falhas ao enviar e-mail no consumer, a mensagem é gravada no stream `mathmatch:emails:dlq` e o registro original recebe ACK para não ficar preso no PEL indefinidamente.

## RestTemplate com timeouts (Asaas)

A integração com o gateway de pagamento Asaas usa um `RestTemplate` dedicado com timeouts configurados para evitar que lentidão do serviço externo bloqueie threads do Tomcat indefinidamente:

```java
@Bean
public RestTemplate asaasRestTemplate() {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(Duration.ofSeconds(5));
    factory.setReadTimeout(Duration.ofSeconds(15));
    return new RestTemplate(factory);
}
```

- **Connect timeout (5s):** tempo máximo para estabelecer conexão TCP com a API Asaas.
- **Read timeout (15s):** tempo máximo para receber resposta após o envio da requisição.

Injetado em `AsaasGatewayService` via construtor, substituindo a instância default `new RestTemplate()` que não tinha limites.

## Lock distribuído (ShedLock)

Em ambientes com múltiplas instâncias da aplicação, jobs `@Scheduled` executariam simultaneamente em todos os nodos, causando lembretes duplicados, cancelamentos redundantes e rollbacks por PK duplicada na gamificação. O **ShedLock** garante que cada job roda em apenas uma instância por vez.

**Infraestrutura:**

- **Tabela `shedlock`** (criada na migration `V15`): armazena locks com nome, timestamp de expiração e identificador da instância que detém o lock.
- `**ShedLockConfig`:** habilita `@EnableSchedulerLock(defaultLockAtMostFor = "10m")` e configura `JdbcTemplateLockProvider` usando o relógio do banco de dados (`usingDbTime()`).

**Jobs protegidos:**


| Job                           | Classe                   | Lock name           | lockAtMostFor | lockAtLeastFor |
| ----------------------------- | ------------------------ | ------------------- | ------------- | -------------- |
| Limpeza de bookings expirados | `BookingCleanupService`  | `booking_cleanup`   | 5m            | 1m             |
| Lembretes de aula             | `BookingReminderService` | `booking_reminder`  | 1m            | 30s            |
| Gamificação (batch)           | `GamificationScheduler`  | `gamification_tick` | 2m            | 30s            |


O `lockAtLeastFor` evita que o job seja reexecutado imediatamente após concluir (útil quando o intervalo de scheduling é menor que o tempo de execução).

## Redis

- `**RedisConfig`:** templates e conexão para cache (`@Cacheable`) e streams de notificações.
- `**RedisStreamConfig`:** beans do stream de e-mails assíncronos; desabilitado no profile `test` (`@Profile("!test")`).
- **Consumer name único:** cada instância JVM registra um consumer com nome `consumer-{uuid}` (8 caracteres aleatórios) no grupo `email-group`. Isso evita conflitos no PEL (Pending Entries List) do Redis quando múltiplas instâncias consomem do mesmo stream — antes da auditoria, todas usavam o nome fixo `"instance-1"`.

## Outros

- `**OpenApiConfig`:** Swagger / OpenAPI 3 (acessível em todos os perfis; considerar restringir em produção via `@Profile("!prod")`).
- `**WebMvcConfig`:** interceptors MVC (rate limit).
- `**AsyncConfig`:** `ThreadPoolTaskExecutor` com core=2, max=10, queue=500 para tasks `@Async`.
- `**ApplicationConfig`:** beans compartilhados (encoder, authentication provider, etc.).

## Diagrama: ciclo de startup da aplicação

```mermaid
flowchart TD
    A[Inicialização Spring Boot] --> B[Validação de ConfigurationProperties]
    B -->|Falha| X[Aplicação NÃO inicia]
    B -->|Sucesso| C[Flyway: migrations V1...V15]
    C --> D[ShedLock: tabela verificada]
    D --> E[Redis Stream Consumer registrado]
    E --> F[Tomcat aceita conexões]
    F --> G["/actuator/health retorna UP"]
    G --> H[Aplicação pronta]
```



## Onde aprofundar


| Tema                          | Documento               |
| ----------------------------- | ----------------------- |
| JWT e fluxos de login         | `auth-flow.md`          |
| Mensagens em tempo real       | `chat-flow.md`          |
| Fila de e-mail e PII nos logs | `notifications-flow.md` |
| Tratamento global de erros    | `shared-flow.md`        |
| Proteções de pagamento        | `wallet-flow.md`        |
| Paginação de histórico        | `booking-flow.md`       |
| Isolamento de batch           | `gamification-flow.md`  |


