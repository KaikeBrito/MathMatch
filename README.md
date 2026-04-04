<div align="center">

# 🧮 MathMatch

**Plataforma de Ensino Descentralizada | Match entre Alunos e Tutores**

[![Quality Gate Status](https://img.shields.io/badge/SonarCloud-Passed-brightgreen?style=for-the-badge&logo=sonarqube&logoColor=white)](https://sonarcloud.io/)
[![Coverage](https://img.shields.io/badge/Coverage-%3E80%25-brightgreen?style=for-the-badge&logo=jacoco&logoColor=white)](https://jacoco.org/)
[![Java 17](https://img.shields.io/badge/Java-17%2B-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://www.java.com/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.x-6DB33F?style=for-the-badge&logo=spring&logoColor=white)](https://spring.io/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15+-336791?style=for-the-badge&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-Streams_|_Cache-DC382D?style=for-the-badge&logo=redis&logoColor=white)](https://redis.io/)
[![WebSockets](https://img.shields.io/badge/WebSockets-STOMP-010101?style=for-the-badge&logo=socketdotio&logoColor=white)]()
[![Docker](https://img.shields.io/badge/Docker-Enabled-2496ED?style=for-the-badge&logo=docker&logoColor=white)](https://www.docker.com/)

</div>

---

## 🎯 Visão Geral do Produto

O **MathMatch** é o *core backend* de uma plataforma digital projetada para democratizar o ensino personalizado. O sistema atua como o elo inteligente entre o aprendizado e o ensino.

O fluxo de negócio abrange desde a pesquisa otimizada de tutores no catálogo, agendamento de horários (*Availability Slots*), até a orquestração completa do **onboarding bancário (KYC)**, **cobrança com split de pagamentos**, e um sistema multicanal de notificações (assíncronas e em **tempo real**) para liberação de acesso à videoaula.

---

## 🏗️ Arquitetura do Sistema

O projeto foi construído sob o padrão de **Monolito Modular**, garantindo a velocidade de desenvolvimento e facilidade de deploy de um monolito, mas com a segregação de responsabilidades de uma arquitetura de microsserviços.

### Diagrama de Contexto (C4 Model)

```mermaid
graph LR
    subgraph Clients ["Client Layer"]
        direction LR
        MobileApp[Mobile App Flutter]
        WebApp[Web App React/Next.js]
    end

    subgraph Edge ["Edge Layer"]
        LB[Load Balancer / API Gateway]
    end

    subgraph Backend ["MathMatch Backend (Modular Monolith)"]
        direction TB
        API[Core API / Controllers]
        SERVICES[Domain Services<br>Booking, Payment, Tutor]
        WORKER[Redis Stream Consumers<br>Async Notifications]
        WS[WebSocket STOMP Broker<br>Real Time Engine]

        API --> SERVICES
        SERVICES --> WORKER
        WORKER -->|Push Notifications| WS
        SERVICES -->|Push Events| WS
    end

    subgraph Data ["Data Layer"]
        direction LR
        Redis[(Redis<br>Cache / Streams)]
        DB[(PostgreSQL<br>ACID Relational)]
    end

    subgraph External ["External Providers"]
        direction TB
        Payment[Asaas Gateway<br>PIX / Splits / KYC]
        Video[LiveKit / Jitsi<br>WebRTC Video]
    end

    MobileApp -->|HTTPS| LB
    WebApp -->|HTTPS| LB
    MobileApp -. WSS STOMP .-> LB
    WebApp -. WSS STOMP .-> LB

    LB --> API
    LB -.-> WS

    SERVICES -->|Read/Write| DB
    SERVICES -->|Cache / Publish| Redis
    Redis -->|Consume Events| WORKER

    SERVICES -->|Create Transactions| Payment
    Payment -.->|Webhooks HMAC| API
    SERVICES -->|Generate Room| Video
```

* **Clean Code & SOLID:** Responsabilidades segregadas rigorosamente. Serviços de domínio não conhecem detalhes da camada web.
* **Injeção de Dependências:** Uso exclusivo de injeção via construtor (Lombok `@RequiredArgsConstructor`), proibindo *Field Injection*.
* **Tratamento global de erros:** Exceções customizadas tratadas centralmente via `@RestControllerAdvice` (`GlobalExceptionHandler`), com payload padronizado (`ErrorResponse`).
* **Resolução de Proxy (Spring AOP):** Utilização da interface `ObjectProvider` onde necessário para contornar *self-invocation* em proxies `@Transactional`.

---

## 🗄️ Modelagem de Dados

A base relacional (PostgreSQL) evolui via **Flyway** (`src/main/resources/db/migration`). O modelo abaixo reflete o **domínio completo atual**: tabelas criadas ou alteradas até **V13**, alinhado às entidades JPA (incluindo campos usados em `ddl-auto: validate` em homologação/produção).

**Fora do DER (mas parte do sistema):** tokens de confirmação de e-mail e fluxos auxiliares podem usar **Redis**; fila de notificações assíncronas usa **Redis Streams** (não são tabelas PostgreSQL).

### Diagrama Entidade-Relacionamento (DER)

```mermaid
erDiagram
    users ||--o{ confirmation_tokens : "email verification"
    users ||--o| tutor_profiles : "has"
    users ||--o| student_profiles : "has"
    users ||--o{ bookings : "student"
    users ||--o{ chat_messages : "sender"
    users ||--o{ chat_messages : "recipient"

    tutor_profiles ||--o{ tutors_subjects_association : "teaches"
    subjects ||--o{ tutors_subjects_association : "taught_by"
    tutor_profiles ||--o{ availability_slots : "offers"
    tutor_profiles ||--o{ bookings : "tutor"
    tutor_profiles ||--o| bank_accounts : "owns"
    tutor_profiles ||--o| wallets : "holds"
    tutor_profiles ||--o{ wallet_transactions : "movements"

    student_profiles ||--o{ student_subjects_interest : "interested_in"
    subjects ||--o{ student_subjects_interest : "interest_for"

    student_profiles ||--o{ student_achievements : "earns"
    achievement_definitions ||--o{ student_achievements : "definition"

    availability_slots ||--o| bookings : "reserved_by"

    bookings ||--o| reviews : "rated_by"
    bookings ||--o{ payments : "billed"
    bookings ||--o| booking_completion_events : "gamification_checkpoint"
    bookings ||--o{ chat_messages : "context"

    payments ||--o| invoices : "nf"

    users {
        uuid id PK
        string name
        string email UK
        string password_hash
        string role
        string cpf UK
        string phone
        date birth_date
        string postal_code
        string address
        string address_number
        string complement
        string province
        boolean active
        boolean is_email_verified
        datetime created_at
    }

    confirmation_tokens {
        uuid id PK
        string token UK
        datetime created_at
        datetime expires_at
        datetime confirmed_at
        uuid user_id FK
    }

    tutor_profiles {
        uuid user_id PK
        string bio
        int hourly_rate_cents
        boolean verified
        string photo_url
        string certification_url
        float average_rating
        int review_count
    }

    subjects {
        uuid id PK
        string name UK
    }

    tutors_subjects_association {
        uuid tutor_id PK
        uuid subject_id PK
    }

    student_profiles {
        uuid user_id PK
        string grade
        string preferred_payment_method
    }

    student_subjects_interest {
        uuid student_id PK
        uuid subject_id PK
    }

    availability_slots {
        uuid id PK
        uuid tutor_id FK
        datetime start_time
        datetime end_time
        boolean is_booked
        bigint version
    }

    bookings {
        uuid id PK
        uuid student_id FK
        uuid tutor_id FK
        uuid slot_id UK
        int price_at_booking_cents
        string status
        string meeting_url
        boolean reminder_sent
        datetime created_at
        datetime updated_at
    }

    booking_completion_events {
        uuid booking_id PK
        datetime processed_at
    }

    achievement_definitions {
        uuid id PK
        string code UK
        string name
        string description
        string criteria_type
        int threshold
        boolean active
        datetime created_at
    }

    student_achievements {
        uuid id PK
        uuid student_id FK
        uuid achievement_id FK
        datetime earned_at
    }

    reviews {
        uuid id PK
        uuid booking_id UK
        int rating
        string comment
        datetime created_at
    }

    payments {
        uuid id PK
        uuid booking_id FK
        string external_reference
        string payment_method
        int gross_amount_cents
        int platform_fee_cents
        int net_amount_cents
        string status
        datetime created_at
        datetime updated_at
    }

    invoices {
        uuid id PK
        uuid payment_id UK
        string external_invoice_number
        string pdf_url
        string status
        int amount_cents
        datetime created_at
    }

    wallets {
        uuid id PK
        uuid tutor_id UK
        int balance_cents
        string currency
        string gateway_account_id
        string gateway_status
        string status
        bigint version
        datetime created_at
        datetime updated_at
    }

    wallet_transactions {
        uuid id PK
        uuid tutor_id FK
        string type
        string status
        int amount_cents
        int balance_after_cents
        string description
        datetime created_at
    }

    bank_accounts {
        uuid id PK
        uuid tutor_id UK
        string pix_key
        string pix_key_type
    }

    chat_messages {
        uuid id PK
        uuid sender_id FK
        uuid recipient_id FK
        uuid booking_id FK
        string content
        boolean is_read
        datetime sent_at
    }
```

### Legado e normalização de matérias

* **V1** criou `tutor_subjects` (lista simples `user_id` + `subject` texto). **V11** introduz o catálogo **`subjects`** e a associação **`tutors_subjects_association`**, migrando dados quando `tutor_subjects` existe. O código atual (`TutorProfile.subjects`) usa apenas o modelo normalizado; a tabela antiga pode ainda existir em bases legadas até remoção manual.

### Domínios estratégicos

1. **Identidade e conformidade (`users`, `confirmation_tokens`):** Autenticação (JWT / Spring Security), papéis (`STUDENT`, `TUTOR`, `ADMIN`), dados para KYC (CPF, nascimento, endereço) e verificação de e-mail.
2. **Catálogo acadêmico (`subjects`, `tutors_subjects_association`, `student_subjects_interest`):** Matérias únicas no catálogo; tutores e alunos referenciam o mesmo vocabulário via associações N:N.
3. **Perfil de tutor (`tutor_profiles`, `availability_slots`):** Bio, preço, mídia, reputação agregada (`average_rating`, `review_count`); slots com **`version`** para concorrência otimista contra *double booking*.
4. **Perfil de aluno (`student_profiles`):** Dados pedagógicos (série), preferência de método de pagamento e interesses em matérias.
5. **Agendamento (`bookings`, `reviews`):** Uma reserva por slot (`slot_id` único); status de ciclo de vida; `reminder_sent` para lembretes; reviews 1:1 com booking (índice único).
6. **Gamificação (`achievement_definitions`, `student_achievements`, `booking_completion_events`):** Catálogo de metas (aulas/horas); concessão idempotente após processar aulas concluídas (checkpoint por `booking_id`).
7. **Financeiro (`payments`, `invoices`, `wallets`, `wallet_transactions`, `bank_accounts`):** Valores em centavos; split plataforma/tutor; carteira do tutor com versionamento; NF vinculada ao pagamento.
8. **Comunicação (`chat_messages`):** Mensagens entre usuários; `booking_id` opcional para contexto; regra de negócio de “interação ativa” implementada no serviço (ver `docs/chat-flow.md`).

Documentação detalhada por fluxo: pasta [`docs/`](docs/) (`auth-flow.md`, `booking-flow.md`, `student-flow.md`, `gamification-flow.md`, etc.).

---

## 🔌 Integrações e Componentes Críticos

### 💸 Gateway de Pagamento (Asaas)

* **Transações PIX & Split Nativo:** Orquestração de chamadas REST (`RestTemplate` com tipagem genérica via `ParameterizedTypeReference`) para gerar cobranças separando a *Platform Fee* do valor líquido do tutor.
* **Onboarding & KYC:** Arquitetura *Fail-Fast*. Cadastros sem dados de compliance mínimos (CPF, CEP, nascimento, etc.) são rejeitados antes de onerar a rede.
* **Webhooks Protegidos:** `WebhookController` valida notificações do gateway (incluindo verificação criptográfica **HMAC SHA256** onde configurado).

### ⚡ Comunicação Real-Time (WebSockets & STOMP)

Transformamos o projeto em uma plataforma reativa utilizando `spring-websocket` e mensageria STOMP para comunicação bidirecional de baixa latência.

* **Segurança JWT no Handshake (Interceptor):** Como navegadores não suportam o header *Authorization* na abertura do WebSocket, implementamos um `JwtChannelInterceptor`. Ele intercepta o frame `CONNECT` do STOMP, valida o JWT e registra a sessão do usuário internamente no Spring Security, bloqueando acessos anônimos na camada de rede.
* **Roteamento privado e Push Notifications:** Integração multicanal onde os *Workers* do Redis chamam o `SimpMessagingTemplate` para enviar notificações em tempo real (ex.: roteamento `/user/{uuid}/queue/notifications`).

### 🛡️ File Storage (CWE-22 Mitigado)

O módulo de upload foi submetido a um endurecimento (*Hardening*) de segurança:

* Neutralização de ataques de **Path Traversal / Salto de Diretório (CWE-22)** utilizando validação estrita e bloqueio de caracteres de navegação (`../`).
* *Whitelisting* de extensões aceitas (ex.: JPG, PNG, PDF conforme regra do serviço).
* O servidor controla o nome do arquivo persistido (ex.: **UUID**), evitando nomes arbitrários perigosos do cliente.

### 🚀 Mensageria e Caching (Redis)

* **Redis Streams:** Desacoplamento de tarefas lentas. O envio de e-mails (confirmação, lembretes) não onera a requisição síncrona do usuário.
* **Spring Cache (`@Cacheable`):** Catálogo de tutores e listagens de reviews com cache de leitura e invalidação via `@CacheEvict` quando aplicável.

---

## 🧪 Engenharia de Qualidade (QA) e Segurança

Desenvolvido sob rigorosos critérios de *Continuous Security* e testes automatizados.

* **Testes unitários:** JUnit 5 e Mockito; uso de `ArgumentCaptor`, `@TempDir` e mocks de STOMP/JWT onde necessário.
* **Testes de integração:** Testcontainers com **PostgreSQL** e **Redis** quando o contexto exige, aproximando o comportamento de produção.
* **Conformidade SonarCloud (Quality Gate Passed):**
* **0 Vulnerabilidades** e **0 Code Smells** (metas de pipeline).
* Código novo com cobertura monitorada via **JaCoCo** e integração com Sonar.

---

*MathMatch Backend API — Desenvolvido com foco em escalabilidade, observabilidade e código limpo.*
