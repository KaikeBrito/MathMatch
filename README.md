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
* **Tratamento Global de Exceções (RFC 7807):** Exceções customizadas (`PaymentGatewayException`, `FileStorageException`) tratadas centralmente via `@ControllerAdvice`.
* **Resolução de Proxy (Spring AOP):** Utilização moderna da interface `ObjectProvider` para contornar problemas de *Self-Invocation* em proxies `@Transactional`.

---

## 🗄️ Modelagem de Dados

A base relacional (PostgreSQL) foi estritamente normalizada visando integridade ACID, isolando de forma segura os domínios financeiros dos domínios operacionais.

### Diagrama Entidade-Relacionamento (DER)

```mermaid
erDiagram
    users ||--o| tutor_profiles : "has"
    users ||--o| student_profiles : "has"
    users ||--o{ bookings : "student books"
    users ||--o{ chat_messages : "sends/receives"
    
    tutor_profiles ||--o{ tutors_subjects_association : "teaches"
    subjects ||--o{ tutors_subjects_association : "taught by"
    tutor_profiles ||--o{ availability_slots : "manages"
    tutor_profiles ||--o{ bookings : "receives"
    tutor_profiles ||--o| bank_accounts : "owns"
    tutor_profiles ||--o| wallets : "holds"
    tutor_profiles ||--o{ wallet_transactions : "has"

    student_profiles ||--o{ student_subjects_interest : "interested in"
    subjects ||--o{ student_subjects_interest : "interest for"

    student_profiles ||--o{ student_achievements : "earns"
    achievement_definitions ||--o{ student_achievements : "awarded to"

    availability_slots ||--o| bookings : "reserved in"
    
    bookings ||--o| reviews : "receives"
    bookings ||--o| payments : "generates"
    bookings ||--o{ chat_messages : "contains"
    bookings ||--o| booking_completion_events : "checkpointed"
    
    payments ||--o| invoices : "issues"

    users {
        uuid id PK
        boolean active
        varchar address
        varchar address_number
        date birth_date
        varchar complement
        varchar cpf
        timestamp created_at
        varchar email
        boolean is_email_verified
        varchar name
        varchar password_hash
        varchar phone
        varchar postal_code
        varchar province
        varchar role
    }

    tutor_profiles {
        uuid user_id PK, FK
        double average_rating
        varchar bio
        varchar certification_url
        integer hourly_rate_cents
        varchar photo_url
        integer review_count
        boolean verified
    }

    student_profiles {
        uuid user_id PK, FK
        varchar grade
    }

    subjects {
        uuid id PK
        varchar name
    }

    tutors_subjects_association {
        uuid tutor_id PK, FK
        uuid subject_id PK, FK
    }

    student_subjects_interest {
        uuid student_id PK, FK
        uuid subject_id PK, FK
    }

    bookings {
        uuid id PK
        timestamp created_at
        varchar meeting_url
        integer price_at_booking_cents
        boolean reminder_sent
        varchar status
        timestamp updated_at
        uuid slot_id FK
        uuid student_id FK
        uuid tutor_id FK
    }

    booking_completion_events {
        uuid booking_id PK, FK
        timestamp processed_at
    }

    achievement_definitions {
        uuid id PK
        varchar code
        varchar name
        varchar description
        varchar criteria_type
        integer threshold
        boolean active
        timestamp created_at
    }

    student_achievements {
        uuid id PK
        uuid student_id FK
        uuid achievement_id FK
        timestamp earned_at
    }

    payments {
        uuid id PK
        timestamp created_at
        varchar external_reference
        integer gross_amount_cents
        varchar payment_method
        integer net_amount_cents
        integer platform_fee_cents
        varchar status
        timestamp updated_at
        uuid booking_id FK
    }

    wallets {
        uuid id PK
        integer balance_cents
        timestamp created_at
        varchar currency
        varchar gateway_account_id
        varchar gateway_status
        varchar status
        timestamp updated_at
        bigint version
        uuid tutor_id FK
    }
    
    wallet_transactions {
        uuid id PK
        integer amount_cents
        integer balance_after_cents
        timestamp created_at
        varchar description
        varchar status
        varchar type
        uuid tutor_id FK
    }

    bank_accounts {
        uuid id PK
        varchar pix_key
        varchar pix_key_type
        uuid tutor_id FK
    }

    invoices {
        uuid id PK
        integer amount_cents
        timestamp created_at
        varchar external_invoice_number
        varchar pdf_url
        varchar status
        uuid payment_id FK
    }

    availability_slots {
        uuid id PK
        timestamp end_time
        boolean is_booked
        timestamp start_time
        bigint version
        uuid tutor_id FK
    }

    reviews {
        uuid id PK
        varchar comment
        timestamp created_at
        integer rating
        uuid booking_id FK
    }

    chat_messages {
        uuid id PK
        varchar content
        boolean is_read
        timestamp sent_at
        uuid booking_id FK
        uuid recipient_id FK
        uuid sender_id FK
    }

```

### Domínios Estratégicos

1. **Domínio de Usuários (`users`, `tutor_profiles`, `subjects`):** Segregação entre dados básicos de autenticação (JWT/Spring Security) e metadados exclusivos de tutoria (rating, biografia, matérias).
2. **Domínio de Agendamento (`availability_slots`, `bookings`, `reviews`):** Uso de controle de concorrência otimista (campo `version` via `@Version` do JPA) na tabela `availability_slots` para impedir *double-booking* na mesma fração de segundo.
3. **Domínio Financeiro (`wallets`, `payments`, `invoices`):** Registro imutável processado estritamente em centavos (`_cents`) para evitar erros de ponto flutuante, espelhando a solidez das engenharias de *Payment Gateways*.

---

## 🔌 Integrações e Componentes Críticos

### 💸 Gateway de Pagamento (Asaas)

* **Transações PIX & Split Nativo:** Orquestração de chamadas REST (`RestTemplate` com tipagem genérica via `ParameterizedTypeReference`) para gerar cobranças separando a *Platform Fee* do valor líquido do tutor.
* **Onboarding & KYC:** Implementação de uma arquitetura *Fail-Fast*. Rejeitamos internamente cadastros que não possuam dados de compliance (CPF, CEP, Nascimento) antes de onerar a rede.
* **Webhooks Protegidos:** `WebhookController` não confia em payloads abertos. Toda notificação de pagamento passa por validação criptográfica cruzada utilizando **HMAC SHA256**.

### ⚡ Comunicação Real-Time (WebSockets & STOMP)

Transformamos o projeto em uma plataforma reativa utilizando `spring-websocket` e mensageria STOMP para comunicação bidirecional de baixa latência.

* **Segurança JWT no Handshake (Interceptor):** Como navegadores não suportam o header *Authorization* na abertura do WebSocket, implementamos um `JwtChannelInterceptor`. Ele intercepta o frame `CONNECT` do STOMP, valida o JWT e registra a sessão do usuário internamente no Spring Security, bloqueando acessos anônimos na camada de rede.
* **Roteamento Privado e Push Notifications:** Integração multicanal onde os *Workers* do Redis chamam o `SimpMessagingTemplate` para enviar pop-ups em tempo real (via roteamento `/user/{uuid}/queue/notifications`) avisando o aluno sobre a confirmação de pagamento instantaneamente.

### 🛡️ File Storage (CWE-22 Mitigado)

O módulo de upload foi submetido a um endurecimento (*Hardening*) de segurança:

* Neutralização completa de ataques de **Path Traversal / Salto de Diretório (CWE-22)** utilizando validação estrita (Regex) e bloqueio de caracteres de navegação (`../`).
* *Whitelisting* impositivo de extensões (apenas JPG, PNG e PDF são aceitos).
* O servidor detém total soberania sobre o nome do arquivo gerado (`UUID`), descartando o input sujo do usuário.

### 🚀 Mensageria e Caching (Redis)

* **Redis Streams:** Desacoplamento de tarefas lentas. O envio de e-mails (Confirmação, Lembretes) não onera a requisição síncrona do usuário.
* **Spring Cache (`@Cacheable`):** Catálogo de tutores salvo em cache de leitura rápida, com serialização customizada para lidar com conversão de classes genéricas e UUIDs, e invalidação cirúrgica via `@CacheEvict`.

---

## 🧪 Engenharia de Qualidade (QA) e Segurança

Desenvolvido sob rigorosos critérios de *Continuous Security* e testes automatizados.

* **Testes Unitários de Alta Fidelidade:** Cobertura detalhada usando JUnit 5 e Mockito. Destaque para a interceptação de eventos assíncronos via `ArgumentCaptor`, simulação de discos virtuais seguros usando `@TempDir`, e mock estrito de pacotes STOMP para provar a invulnerabilidade do `JwtChannelInterceptor`.
* **Testes de Integração com Testcontainers:** Rejeição do uso de bancos em memória (H2) em favor de containers efêmeros e reais do **PostgreSQL** e **Redis**, garantindo 100% de paridade com o comportamento de Produção.
* **Conformidade SonarCloud (Quality Gate Passed):**
* **0 Vulnerabilidades** e **0 Code Smells**.
* Código novo submetido a rigor de **>80% de cobertura (Coverage)** através da integração de pipeline via *JaCoCo*.



---

*MathMatch Backend API - Desenvolvido com foco em escalabilidade, observabilidade e código limpo.*

```

```
