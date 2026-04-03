# Domínio: Arquivos (Files)

Servir arquivos já **persistidos no storage** configurado na aplicação (ex.: avatares enviados pelo módulo de tutores). Upload em si é tratado em outros fluxos (ex. `PATCH /api/v1/tutors/me/avatar`); este módulo expõe apenas **download/stream** por nome.

## Endpoint (`/api/v1/files`)

| Método | Caminho | Auth | Descrição |
|--------|---------|------|-----------|
| GET | `/{fileName:.+}` | Requer JWT (não está em `permitAll` do `SecurityConfig`) | Retorna o recurso com `Content-Type` inferido ou `application/octet-stream` |

- **Controller:** `modules.files.FileController`
- **Serviço:** `modules.files.FileStorageService` (`loadFileAsResource`, validações de path/armazenamento)

## Comportamento

- Resposta **inline** (`Content-Disposition: inline`) para visualização no browser quando aplicável.
- Falhas de arquivo inexistente ou path inválido propagam exceções mapeadas no `GlobalExceptionHandler` (`MyFileNotFoundException` → 404, `FileStorageException` → 400).

## Diagrama: obter arquivo

```mermaid
sequenceDiagram
    participant Client
    participant FileController
    participant Storage as FileStorageService

    Client->>FileController: GET /api/v1/files/{fileName} + JWT
    FileController->>Storage: loadFileAsResource(fileName)
    Storage-->>FileController: Resource
    FileController-->>Client: 200 + Content-Type + body
```
