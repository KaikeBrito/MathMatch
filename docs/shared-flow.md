# Pacote compartilhado (shared)

Tipos reutilizados entre módulos: **tratamento global de erros HTTP**, exceções de domínio comuns, utilitários e **evento** de domínio usado na integração pagamento → negócio.

## Exceções e API de erro

- **`GlobalExceptionHandler` (`@RestControllerAdvice`):** padroniza corpo `ErrorResponse` com timestamp, status, título, mensagem e path.
  - `MyFileNotFoundException` → **404**
  - `ResourceNotFoundException` → **404**
  - `FileStorageException` → **400**
  - `IllegalArgumentException` → **400**
  - `InvalidTokenException` → **400**
  - `BadCredentialsException` → **401** (mapa simples `error`)
  - `Exception` (genérico) → **500** (mensagem genérica ao cliente)
- **`BusinessException`:** base para erros de regra de negócio (handlers adicionais podem ser registrados conforme necessidade).
- **`ErrorResponse`:** DTO do payload de erro.

## Outros

- **`DateUtils`:** helpers de data/hora compartilhados.
- **`PaymentConfirmedEvent`:** evento de domínio relacionado à confirmação de pagamento (publicação/consumo conforme uso no módulo de payment/booking).

Serviços devem preferir exceções já mapeadas ou `ResponseStatusException` onde o Spring já define o status; o advice cobre os casos centralizados acima.
