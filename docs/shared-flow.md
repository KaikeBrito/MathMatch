# Pacote compartilhado (shared)

Tipos reutilizados entre módulos: **tratamento global de erros HTTP**, exceções de domínio comuns, utilitários e **evento** de domínio usado na integração pagamento → negócio.

---

## Exceções e API de erro

### Formato padronizado: `ErrorResponse`

Todas as respostas de erro da aplicação seguem o mesmo DTO:

```json
{
  "timestamp": "2026-04-08T14:30:00",
  "status": 400,
  "error": "Erro de validação",
  "message": "phone: O telefone é obrigatório",
  "path": "/api/v1/users/me"
}
```

Esse formato é utilizado pelo `GlobalExceptionHandler` (dentro dos controllers), pelo `JwtAuthenticationFilter` (antes dos controllers, na camada de filtro) e pelo `RateLimitInterceptor` (na camada de interceptor MVC). Isso garante que o cliente **sempre** recebe a mesma estrutura, independentemente de onde o erro ocorra.

### Handlers registrados no `GlobalExceptionHandler`

O `@RestControllerAdvice` centraliza o mapeamento de exceções para respostas HTTP semânticas:

| Exceção | Status HTTP | Quando ocorre |
|---------|-------------|---------------|
| `MethodArgumentNotValidException` | **400** Bad Request | Campos de DTO inválidos (ex.: `@NotBlank`, `@Size`) |
| `HttpMessageNotReadableException` | **400** Bad Request | JSON malformado no corpo da requisição |
| `MethodArgumentTypeMismatchException` | **400** Bad Request | Parâmetro de URL com tipo errado (ex.: UUID inválido) |
| `ConstraintViolationException` | **400** Bad Request | Validação em path/query params (`@Validated` em controller) |
| `IllegalArgumentException` | **400** Bad Request | Regras de negócio violadas (ex.: senha fraca, email duplicado) |
| `InvalidTokenException` | **400** Bad Request | Token de confirmação/reset expirado ou inválido |
| `FileStorageException` | **400** Bad Request | Erro no processamento de arquivo (tipo, tamanho, path traversal) |
| `BadCredentialsException` | **401** Unauthorized | E-mail ou senha incorretos no login |
| `AccessDeniedException` | **403** Forbidden | `@PreAuthorize` falhou (ex.: STUDENT tentando acessar rota de TUTOR) |
| `MyFileNotFoundException` | **404** Not Found | Arquivo solicitado não existe no storage |
| `ResourceNotFoundException` | **404** Not Found | Entidade genérica não encontrada |
| `DataIntegrityViolationException` | **409** Conflict | Violação de constraint no banco (ex.: unique index) |
| `PaymentGatewayException` | **502** Bad Gateway | Erro na comunicação com gateway externo (Asaas) |
| `ResponseStatusException` | **dinâmico** | Status e mensagem extraídos da exceção (usado nos services com `throw new ResponseStatusException(...)`) |
| `Exception` (fallback) | **500** Internal Server Error | Qualquer exceção não capturada acima |

### Respostas de erro fora dos controllers

Alguns erros ocorrem **antes** de o request chegar ao controller:

| Componente | Situação | Status | Formato |
|-----------|----------|--------|---------|
| `JwtAuthenticationFilter` | Token Bearer inválido/expirado | **401** | `ErrorResponse` JSON |
| `RateLimitInterceptor` | Limite de requisições excedido | **429** | `ErrorResponse` JSON |
| `RestAuthenticationEntryPoint` | Nenhum token e rota requer autenticação | **401** | JSON definido pelo entry point |
| `RestAccessDeniedHandler` | Negação na camada de filter chain (não `@PreAuthorize`) | **403** | JSON definido pelo handler |

### Diagrama: fluxo de tratamento de erros

```mermaid
flowchart TD
    REQ[Request HTTP] --> FILTER[JwtAuthenticationFilter]
    FILTER -->|Token inválido| ERR401[401 ErrorResponse JSON]
    FILTER -->|Token OK ou sem token| RATE[RateLimitInterceptor]
    RATE -->|Limite excedido| ERR429[429 ErrorResponse JSON]
    RATE -->|Permitido| SECURITY[Spring Security]
    SECURITY -->|Sem autenticação| ENTRY[RestAuthenticationEntryPoint: 401]
    SECURITY -->|Sem autorização| DENIED[RestAccessDeniedHandler: 403]
    SECURITY -->|Autorizado| CONTROLLER[Controller + Service]
    CONTROLLER -->|Exceção lançada| HANDLER[GlobalExceptionHandler]
    HANDLER --> RESPONSE[ErrorResponse JSON com status semântico]
    CONTROLLER -->|Sucesso| OK[200/201 Response normal]
```

## Outros

- **`DateUtils`:** helpers de data/hora compartilhados (formatação para notificações, etc.).
- **`PaymentConfirmedEvent`:** evento de domínio relacionado à confirmação de pagamento (publicação/consumo conforme uso no módulo de payment/booking).
- **`ErrorResponse`:** record imutável com `timestamp`, `status`, `error`, `message` e `path`.

Serviços devem preferir exceções já mapeadas (tabela acima) ou `ResponseStatusException` para casos pontuais. O `GlobalExceptionHandler` cobre todos os cenários centralizados; erros nas camadas de filtro e interceptor são tratados in-loco com o mesmo formato.
