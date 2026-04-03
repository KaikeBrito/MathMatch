# Domínio: Autenticação (Auth)

Fluxos de cadastro, login, confirmação de e-mail e recuperação de senha. Tokens JWT (access + refresh) são emitidos pelo serviço de autenticação; rotas protegidas passam pelo filtro JWT após o login.

## Endpoints principais

| Método | Caminho | Descrição |
|--------|---------|-----------|
| POST | `/api/v1/auth/signup` | Cadastro (rate limit: 3/h) |
| POST | `/api/v1/auth/login` | Login (rate limit: 5/min) |
| GET | `/api/v1/auth/confirm?token=` | Confirmação de e-mail |
| POST | `/api/v1/auth/forgot-password` | Solicita recuperação de senha (e-mail com link se o usuário existir) |
| POST | `/api/v1/auth/reset-password` | Redefine senha com token válido (`ResetPasswordRequestDTO`) |

Rotas em `/api/v1/auth/**` são ignoradas pelo `JwtAuthenticationFilter` (não exigem `Authorization`).

O `AuthService` também expõe `refreshToken(RefreshTokenRequest)` para renovação de access token; se ainda não houver endpoint REST público mapeado para ele, o cliente pode usar apenas os tokens retornados em signup/login até um `/refresh` ser adicionado.

## Componentes

- **Controller:** `com.example.mathmatch.modules.auth.controller.AuthController`
- **Service:** `com.example.mathmatch.modules.auth.service.AuthService`
- **Repositórios / infra:** `UserRepository`, `TutorProfileRepository` (cadastro de tutor), `RedisTemplate` (tokens de confirmação/recuperação), `NotificationService`, `JwtService`, `AuthenticationManager`, `PasswordEncoder`

## Diagrama: login (requisição → persistência)

```mermaid
sequenceDiagram
    participant Client
    participant AuthController
    participant AuthService
    participant AuthenticationManager
    participant UserRepository
    participant DB as Database
    participant JwtService

    Client->>AuthController: POST /api/v1/auth/login
    AuthController->>AuthService: login(LoginRequest)
    AuthService->>AuthenticationManager: authenticate(credentials)
    AuthenticationManager->>UserRepository: loadUserByUsername (via UserDetailsService)
    UserRepository->>DB: SELECT users ...
    DB-->>UserRepository: User
    UserRepository-->>AuthenticationManager: UserDetails
    AuthenticationManager-->>AuthService: authenticated
    AuthService->>JwtService: generateToken / generateRefreshToken
    JwtService-->>AuthService: JWT strings
    AuthService-->>AuthController: AuthResponse
    AuthController-->>Client: 200 + tokens
```

## Diagrama: requisição autenticada (JWT)

```mermaid
sequenceDiagram
    participant Client
    participant JwtAuthenticationFilter
    participant UserDetailsService
    participant UserRepository
    participant DB as Database
    participant Controller as API_Controller

    Client->>JwtAuthenticationFilter: Request + Authorization Bearer
    JwtAuthenticationFilter->>JwtAuthenticationFilter: extract JWT, skip if /api/v1/auth
    JwtAuthenticationFilter->>UserDetailsService: loadUserByUsername(subject)
    UserDetailsService->>UserRepository: findByEmail
    UserRepository->>DB: SELECT users ...
    DB-->>UserRepository: User
    UserRepository-->>JwtAuthenticationFilter: UserDetails
    JwtAuthenticationFilter->>JwtAuthenticationFilter: validate token, SecurityContext
    JwtAuthenticationFilter->>Controller: doFilter (authenticated)
```
