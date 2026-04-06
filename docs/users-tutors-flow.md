# Domínio: Usuários genéricos e Tutores

Separação entre **perfil de usuário** (identidade: nome, telefone, etc.) e **perfil de tutor** (bio, valor hora, matérias, disponibilidade, avatar).

## Users (`/api/v1/users`)

| Método | Caminho | Auth | Descrição |
|--------|---------|------|-----------|
| GET | `/api/v1/users/me` | JWT | Lê dados básicos do usuário logado |
| PUT | `/api/v1/users/me` | JWT | Atualiza nome e telefone |

- **Controller:** `modules.user.controller.UserController`
- **Service:** `modules.user.service.UserService`
- **Persistência:** `UserRepository` → tabela `users`

## Catálogo de matérias (`/api/v1/subjects`)

| Método | Caminho | Auth | Descrição |
|--------|---------|------|-----------|
| GET | `/api/v1/subjects` | Público (permitAll) | Lista todas as matérias (`id`, `name`), ordenadas por nome |

- **Controller:** `modules.tutor.controller.SubjectController`
- **Persistência:** `SubjectRepository` → tabela `subjects`

Para as matérias de **interesse do aluno** logado, usar `GET /api/v1/students/me/subjects` (ver `student-flow.md`).

## Tutors (`/api/v1/tutors`)

| Método | Caminho | Auth | Descrição |
|--------|---------|------|-----------|
| GET | `/api/v1/tutors` | Público (permitAll) | Busca paginada com `subject`, `maxPrice` |
| GET | `/api/v1/tutors/{id}` | Público | Perfil do tutor |
| GET/PUT | `/api/v1/tutors/me` | `ROLE_TUTOR` | Ler / atualizar perfil do tutor logado |
| PATCH | `/api/v1/tutors/me/avatar` | `ROLE_TUTOR` | Upload de foto |
| GET | `/api/v1/tutors/{id}/availability` | Público | Slots livres |
| GET/POST/DELETE | `/api/v1/tutors/me/availability` | `ROLE_TUTOR` | Gerir próprios horários |

- **Controller:** `modules.tutor.controller.TutorController`
- **Service:** `modules.tutor.service.TutorService`
- **Persistência:** `TutorProfileRepository`, `AvailabilitySlotRepository`, `SubjectRepository` → tabelas `tutor_profiles`, `availability_slots`, `subjects`, associações

## Diagrama: atualização do perfil genérico (PUT /users/me)

```mermaid
sequenceDiagram
    participant Client
    participant UserController
    participant UserService
    participant UserRepository
    participant DB as Database

    Client->>UserController: PUT /api/v1/users/me + JWT + JSON
    UserController->>UserService: updateMyProfile(userId, UpdateUserRequestDTO)
    UserService->>UserRepository: findById(userId)
    UserRepository->>DB: SELECT users ...
    DB-->>UserRepository: User
    UserRepository-->>UserService: User
    UserService->>UserService: setName, setPhone
    UserService->>UserRepository: save(user)
    UserRepository->>DB: UPDATE users ...
    UserService-->>UserController: UserResponseDTO.fromEntity
    UserController-->>Client: 200 OK
```

## Diagrama: busca pública de tutores (GET /tutors)

```mermaid
sequenceDiagram
    participant Client
    participant TutorController
    participant TutorService
    participant TutorProfileRepository
    participant DB as Database

    Client->>TutorController: GET /api/v1/tutors?subject=&maxPrice=&page=&size=
    TutorController->>TutorService: searchTutors(subject, maxPrice, page, size)
    TutorService->>TutorProfileRepository: searchTutors(..., Pageable)
    TutorProfileRepository->>DB: SELECT TutorProfile JOIN subjects ...
    DB-->>TutorProfileRepository: Page of TutorProfile
    TutorProfileRepository-->>TutorService: Page
    TutorService->>TutorService: mapToResponse (por entidade)
    TutorService-->>TutorController: Page TutorResponse
    TutorController-->>Client: 200 OK
```
