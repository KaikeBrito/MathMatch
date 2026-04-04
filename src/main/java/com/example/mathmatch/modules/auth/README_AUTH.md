# Documentação da Arquitetura MathMatch

## 1. Serviço de Autenticação (Auth)
Responsável por criar contas e gerar o token de segurança.

```mermaid
graph LR
    User([Usuário]) -->|1. Request Login/Register| AuthController
    
    subgraph "Módulo Auth"
        AuthController --> AuthService
        AuthService -->|2. Verifica Email| UserRepo[(User DB)]
        
        AuthService --> Check{Ação?}
        
        Check -- Registrar --> Hash[3. Encrypt Password]
        Hash --> SaveUser[4. Salva Usuário]
        
        Check -- Login --> Validate[3. Valida Senha]
        Validate -->|Senha OK| GenJWT[4. Gera Token JWT]
        Validate -->|Senha Errada| Error[Retorna 403]
    end
    
    SaveUser --> UserRepo
    GenJWT --> User
    
    style User fill:#f9f,stroke:#333
