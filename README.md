Esta arquitetura foi desenhada priorizando robustez para transações financeiras (Java), velocidade de desenvolvimento mobile (Flutter) e baixo custo inicial de infraestrutura, com capacidade de escalar horizontalmente.

### 1. Diagrama de Alto Nível (C4 Container Level)

```mermaid
graph LR
    %% Definição dos Clientes no Topo
    subgraph Clients ["Client Layer"]
        direction LR
        MobileApp[Mobile App Flutter]
        WebApp[Web App React/Next.js]
    end

    %% Camada de Borda Abaixo dos Clientes
    subgraph Edge ["Edge Layer"]
        LB[Load Balancer / API Gateway]
    end

    %% Backend Services no Centro
    subgraph Backend ["Backend Services (AWS/DO)"]
        direction TB
        API[Core API Service<br>Java Spring Boot 3]
        WORKER[Async Worker<br>Java Spring Boot]
    end

    %% Data Layer na Base
    subgraph Data ["Data Layer"]
        direction LR
        Redis[(Redis<br>Cache/Session/Queues)]
        DB[(PostgreSQL<br>Primary + Read Replica)]
        S3[Object Storage<br>S3/Spaces]
    end

    %% Serviços Externos nas Laterais
    subgraph External ["External Services"]
        direction TB
        Payment[Payment Gateway<br>Stripe/Pagar.me]
        Video[Video PaaS<br>LiveKit/Daily.co]
        PushApp[Push/Email<br>FCM/SendGrid]
    end

    %% --- FLUXO PRINCIPAL (Top-Down) ---
    MobileApp -->|HTTPS/WSS| LB
    WebApp -->|HTTPS/WSS| LB
    LB --> API

    %% --- FLUXO DO BACKEND PARA DADOS ---
    API -->|Read/Write| DB
    API -->|Hot Data/Session| Redis
    API -->|Publish Events| Redis
    API -->|Store Files| S3

    %% --- FLUXO ASSÍNCRONO (Worker) ---
    Redis -->|Consume Jobs| WORKER
    WORKER -->|Update Status| DB

    %% --- CONEXÕES COM SERVIÇOS EXTERNOS (Laterais) ---
    %% Fluxo de Pagamento
    API -->|Create Transaction| Payment
    Payment -.->|Webhook Confirmation| API

    %% Fluxo de Vídeo
    API -->|Generate Token/Room| Video
    MobileApp -.->|WebRTC Media Stream| Video
    WebApp -.->|WebRTC Media Stream| Video

    %% Fluxo de Notificação
    WORKER -->|Send Notif| PushApp

    %% Ajustes de Layout (Links Invisíveis para forçar posicionamento)
    External ~~~ Backend
    Data ~~~ External
```

### 2. Justificativa do Stack Tecnológico

* **Backend: Java 17 + Spring Boot 3:** Escolha sólida para marketplaces. O Spring Data JPA facilita a modelagem complexa de dados, e o Spring Security oferece integração robusta com OAuth2/JWT. A tipagem estática previne erros comuns em lógica financeira.
* **Mobile: Flutter:** Permite lançar iOS e Android com um único codebase. O MVP exige performance nativa para vídeo e notificações, onde o Flutter se destaca frente ao React Native em consistência de UI.
* **Banco: PostgreSQL:** Suporte a dados relacionais complexos (agendamentos, transações) e JSONB para flexibilidade (ex: metadados de configuração de aula).
* **Cache/Filas: Redis:** Usado para cache de disponibilidade (leitura rápida na busca), gestão de sessão de usuário e como *message broker* leve para tarefas assíncronas (enviar e-mails, processar webhooks).
* **Vídeo: LiveKit (Cloud ou Self-hosted):** Melhor custo-benefício que Twilio Video. SDKs excelentes para Flutter e React. Abstrai a complexidade bruta do WebRTC (STUN/TURN servers).

---

### 3. Modelo de Dados Simplificado (Schema Relacional)

Diagrama Entidade-Relacionamento (DER)
Abaixo encontra-se a representação visual completa das tabelas e relacionamentos do banco de dados.
![Diagrama Entidade-Relacionamento](uploads/assets/matchMathDragram.png)

Principais tabelas e relacionamentos para o MVP:

1. **`users`**:
* `id` (UUID, PK), `email` (Unique), `password_hash`, `role` (ENUM: STUDENT, TUTOR, ADMIN), `created_at`.


2. **`tutor_profiles`**:
* `user_id` (FK), `bio` (Text), `subjects` (Array/JSONB), `hourly_rate_cents` (Int - *sempre use inteiros para moeda*), `verified` (Bool).


3. **`availabilities`**:
* `id`, `tutor_id` (FK), `day_of_week` (Int 0-6), `start_time` (Time), `end_time` (Time), `is_recurring` (Bool).


4. **`bookings`** (Core da transação):
* `id`, `student_id` (FK), `tutor_id` (FK), `start_at` (Timestamp), `end_at` (Timestamp), `status` (ENUM: PENDING, CONFIRMED, COMPLETED, CANCELED), `total_amount_cents`, `meeting_url`.


5. **`payments`**:
* `id`, `booking_id` (FK), `provider_id` (Stripe ID), `status` (ENUM: AUTHORIZED, CAPTURED, REFUNDED), `platform_fee_cents`.


6. **`reviews`**:
* `booking_id` (FK), `rating` (1-5), `comment` (Text).


7. **`messages`** (Chat simples):
* `id`, `sender_id`, `receiver_id`, `content`, `sent_at`.



---

### 4. Endpoints REST Essenciais

Autenticação via **Bearer Token (JWT)** em todos os endpoints, exceto Login/Register.

#### A. Autenticação & Perfil

* **POST** `/api/v1/auth/login`
* *Request:* `{ "email": "...", "password": "..." }`
* *Response:* `{ "token": "eyJh...", "user": { "id": "...", "role": "STUDENT" } }`


* **POST** `/api/v1/users/tutor-profile`
* *Desc:* Cria perfil de professor.
* *Request:* `{ "bio": "...", "subjects": ["Math", "Physics"], "hourly_rate": 5000 }`



#### B. Busca & Disponibilidade

* **POST** `/api/v1/tutors/availability`
* *Desc:* Professor define slots.
* *Request:* `{ "slots": [{ "start": "2023-10-10T14:00:00Z", "end": "2023-10-10T15:00:00Z" }] }`


* **GET** `/api/v1/tutors/search`
* *Query Params:* `?subject=Math&min_price=2000&max_price=8000&date=2023-10-10`
* *Response:* Lista de objetos `TutorProfile` com `available_slots`.



#### C. Agendamento & Vídeo

* **POST** `/api/v1/bookings`
* *Desc:* Reserva um slot (cria booking com status PENDING).
* *Request:* `{ "tutor_id": "uuid", "slot_start": "ISO8601", "payment_method_id": "pm_123" }`
* *Response:* `{ "booking_id": "uuid", "status": "PENDING_PAYMENT" }`


* **GET** `/api/v1/bookings/{id}/join`
* *Desc:* Gera token para sala de vídeo (LiveKit). Só funciona 5 min antes da aula.
* *Response:* `{ "room_token": "eyJ...", "room_name": "room_uuid", "ws_url": "wss://..." }`



#### D. Pagamentos & Avaliação

* **POST** `/api/v1/webhooks/stripe`
* *Desc:* Endpoint público (seguro por assinatura) para receber confirmação de pagamento. Atualiza booking para CONFIRMED.


* **POST** `/api/v1/bookings/{id}/reviews`
* *Request:* `{ "rating": 5, "comment": "Excellent!" }`



---

### 5. Estratégia de Operações e Infraestrutura

#### Escalabilidade

* **Horizontal:** A aplicação Spring Boot será *stateless*. As sessões ficam no Redis, permitindo subir N containers da API atrás do Load Balancer conforme o uso de CPU aumenta.
* **Banco de Dados:** Iniciar com uma instância sólida (ex: AWS RDS t3.medium). Quando a leitura ficar lenta (muitas buscas), adicionar **Read Replicas** e apontar as consultas de busca (`GET /tutors`) para elas.

#### Filas (Async Processing)

Para não travar a API principal, usamos **Redis Streams** ou um serviço gerenciado (SQS/RabbitMQ):

1. **Fila de Notificações:** Enviar push/email de lembrete 15 min antes da aula.
2. **Fila de Vídeo:** Ao confirmar pagamento, um worker cria a sala no provedor de vídeo e salva a URL no banco.
3. **Fila de Pagamento:** Processar repasses para professores (payouts) em lote (D+30 ou conforme regra).

#### Backup e Segurança

* **Backup:** Snapshots automáticos diários do PostgreSQL (retenção 7 dias) + WAL archiving para Point-in-Time Recovery (PITR).
* **LGPD:** Criptografia em repouso (KMS) para dados sensíveis. O campo CPF e dados bancários não devem trafegar em logs.
* **Network:** API e DB em subrede privada (VPC), apenas Load Balancer exposto na subrede pública.

#### Observabilidade

* **Logs:** Centralizar logs JSON estruturados (Logback) enviando para **CloudWatch** ou stack **ELK** (Elasticsearch/Logstash/Kibana).
* **Métricas:** Expor endpoint `/actuator/prometheus` no Spring Boot. Monitorar: Latência de API, Taxa de Erro HTTP 5xx, Pool de Conexões do DB e CPU.
* **Tracing:** Implementar **OpenTelemetry** para rastrear a requisição desde o Mobile -> API -> DB -> Payment Gateway. Essencial para debugar falhas de pagamento.

### 6. Estrutura do código
#### File Tree: mathmatch
**Root Path:** `c:\Users\kaike\eclipse-workspace-2025\mathmatch`

```
├── 📁 .mvn
│   └── 📁 wrapper
│       └── 📄 maven-wrapper.properties
├── 📁 src
│   ├── 📁 main
│   │   ├── 📁 java
│   │   │   └── 📁 com
│   │   │       └── 📁 example
│   │   │           └── 📁 mathmatch
│   │   │               ├── 📁 config
│   │   │               │   ├── ☕ ApplicationConfig.java
│   │   │               │   ├── ☕ AsyncConfig.java
│   │   │               │   ├── ☕ CorsConfig.java
│   │   │               │   ├── ☕ JwtAuthenticationFilter.java
│   │   │               │   ├── ☕ OpenApiConfig.java
│   │   │               │   ├── ☕ RedisConfig.java
│   │   │               │   ├── ☕ RedisStreamConfig.java
│   │   │               │   ├── ☕ SecurityConfig.java
│   │   │               │   └── ☕ WebSocketConfig.java
│   │   │               ├── 📁 modules
│   │   │               │   ├── 📁 auth
│   │   │               │   │   ├── 📁 controller
│   │   │               │   │   │   └── ☕ AuthController.java
│   │   │               │   │   ├── 📁 dto
│   │   │               │   │   │   ├── ☕ AuthResponse.java
│   │   │               │   │   │   ├── ☕ LoginRequest.java
│   │   │               │   │   │   ├── ☕ RefreshTokenRequest.java
│   │   │               │   │   │   └── ☕ SignupRequest.java
│   │   │               │   │   ├── 📁 model
│   │   │               │   │   │   ├── ☕ Role.java
│   │   │               │   │   │   └── ☕ User.java
│   │   │               │   │   ├── 📁 repository
│   │   │               │   │   │   └── ☕ UserRepository.java
│   │   │               │   │   ├── 📁 service
│   │   │               │   │   │   ├── ☕ AuthService.java
│   │   │               │   │   │   └── ☕ JwtService.java
│   │   │               │   │   └── 📁 utils
│   │   │               │   │       └── ☕ AuthHelper.java
│   │   │               │   ├── 📁 booking
│   │   │               │   │   ├── 📁 controller
│   │   │               │   │   │   └── ☕ BookingController.java
│   │   │               │   │   ├── 📁 dto
│   │   │               │   │   │   ├── ☕ BookingHistoryDTO.java
│   │   │               │   │   │   ├── ☕ BookingResponseDTO.java
│   │   │               │   │   │   └── ☕ CreateBookingDTO.java
│   │   │               │   │   ├── 📁 model
│   │   │               │   │   │   ├── ☕ Booking.java
│   │   │               │   │   │   └── ☕ BookingStatus.java
│   │   │               │   │   ├── 📁 repository
│   │   │               │   │   │   └── ☕ BookingRepository.java
│   │   │               │   │   └── 📁 service
│   │   │               │   │       ├── ☕ BookingCleanupService.java
│   │   │               │   │       ├── ☕ BookingReminderService.java
│   │   │               │   │       ├── ☕ BookingService.java
│   │   │               │   │       └── ☕ MeetingLinkService.java
│   │   │               │   ├── 📁 communication
│   │   │               │   │   ├── 📁 controller
│   │   │               │   │   │   └── ☕ ChatController.java
│   │   │               │   │   ├── 📁 dto
│   │   │               │   │   │   └── ☕ ChatMessageDTO.java
│   │   │               │   │   ├── 📁 model
│   │   │               │   │   │   └── ☕ ChatMessage.java
│   │   │               │   │   ├── 📁 repository
│   │   │               │   │   │   └── ☕ ChatRepository.java
│   │   │               │   │   └── 📁 service
│   │   │               │   │       └── ☕ ChatService.java
│   │   │               │   ├── 📁 files
│   │   │               │   │   ├── ☕ FileController.java
│   │   │               │   │   └── ☕ FileStorageService.java
│   │   │               │   ├── 📁 notifications
│   │   │               │   │   ├── 📁 async
│   │   │               │   │   │   ├── ☕ RedisStreamConsumer.java
│   │   │               │   │   │   └── ☕ RedisStreamProducer.java
│   │   │               │   │   ├── 📁 dto
│   │   │               │   │   │   └── ☕ EmailRequest.java
│   │   │               │   │   ├── 📁 enums
│   │   │               │   │   │   └── ☕ NotificationType.java
│   │   │               │   │   └── 📁 service
│   │   │               │   │       ├── 📁 impl
│   │   │               │   │       └── ☕ NotificationService.java
│   │   │               │   ├── 📁 payment
│   │   │               │   │   ├── 📁 controller
│   │   │               │   │   │   ├── ☕ PaymentController.java
│   │   │               │   │   │   ├── ☕ WalletController.java
│   │   │               │   │   │   └── ☕ WebhookController.java
│   │   │               │   │   ├── 📁 dto
│   │   │               │   │   │   ├── ☕ BankAccountDTO.java
│   │   │               │   │   │   ├── ☕ GatewayResponse.java
│   │   │               │   │   │   ├── ☕ PaymentRequest.java
│   │   │               │   │   │   ├── ☕ PaymentResponse.java
│   │   │               │   │   │   ├── ☕ WalletSummaryDTO.java
│   │   │               │   │   │   ├── ☕ WalletTransactionResponse.java
│   │   │               │   │   │   ├── ☕ WebhookEvent.java
│   │   │               │   │   │   └── ☕ WithdrawRequestDTO.java
│   │   │               │   │   ├── 📁 enums
│   │   │               │   │   │   ├── ☕ InvoiceStatus.java
│   │   │               │   │   │   ├── ☕ PaymentMethod.java
│   │   │               │   │   │   ├── ☕ PaymentStatus.java
│   │   │               │   │   │   ├── ☕ TransactionStatus.java
│   │   │               │   │   │   ├── ☕ TransactionType.java
│   │   │               │   │   │   ├── ☕ WalletGatewayStatus.java
│   │   │               │   │   │   └── ☕ WalletStatus.java
│   │   │               │   │   ├── 📁 event
│   │   │               │   │   ├── 📁 gateway
│   │   │               │   │   │   ├── 📁 impl
│   │   │               │   │   │   ├── 📁 mock
│   │   │               │   │   │   ├── ☕ InvoiceGateway.java
│   │   │               │   │   │   └── ☕ PaymentGateway.java
│   │   │               │   │   ├── 📁 model
│   │   │               │   │   │   ├── ☕ BankAccount.java
│   │   │               │   │   │   ├── ☕ Invoice.java
│   │   │               │   │   │   ├── ☕ Payment.java
│   │   │               │   │   │   ├── ☕ Wallet.java
│   │   │               │   │   │   └── ☕ WalletTransaction.java
│   │   │               │   │   ├── 📁 repository
│   │   │               │   │   │   ├── ☕ BankAccountRepository.java
│   │   │               │   │   │   ├── ☕ InvoiceRepository.java
│   │   │               │   │   │   ├── ☕ PaymentRepository.java
│   │   │               │   │   │   ├── ☕ WalletRepository.java
│   │   │               │   │   │   └── ☕ WalletTransactionRepository.java
│   │   │               │   │   └── 📁 service
│   │   │               │   │       ├── ☕ InvoiceService.java
│   │   │               │   │       ├── ☕ PaymentService.java
│   │   │               │   │       └── ☕ WalletService.java
│   │   │               │   ├── 📁 review
│   │   │               │   │   ├── 📁 controller
│   │   │               │   │   │   └── ☕ ReviewController.java
│   │   │               │   │   ├── 📁 dto
│   │   │               │   │   │   ├── ☕ CreateReviewDTO.java
│   │   │               │   │   │   └── ☕ ReviewResponseDTO.java
│   │   │               │   │   ├── 📁 model
│   │   │               │   │   │   └── ☕ Review.java
│   │   │               │   │   ├── 📁 repository
│   │   │               │   │   │   └── ☕ ReviewRepository.java
│   │   │               │   │   └── 📁 service
│   │   │               │   │       └── ☕ ReviewService.java
│   │   │               │   └── 📁 tutor
│   │   │               │       ├── 📁 controller
│   │   │               │       │   └── ☕ TutorController.java
│   │   │               │       ├── 📁 dto
│   │   │               │       │   ├── ☕ AvailabilityRequest.java
│   │   │               │       │   ├── ☕ AvailabilityResponse.java
│   │   │               │       │   ├── ☕ TutorProfileRequest.java
│   │   │               │       │   └── ☕ TutorResponse.java
│   │   │               │       ├── 📁 model
│   │   │               │       │   ├── ☕ AvailabilitySlot.java
│   │   │               │       │   ├── ☕ Subject.java
│   │   │               │       │   └── ☕ TutorProfile.java
│   │   │               │       ├── 📁 repository
│   │   │               │       │   ├── ☕ AvailabilitySlotRepository.java
│   │   │               │       │   ├── ☕ SubjectRepository.java
│   │   │               │       │   └── ☕ TutorProfileRepository.java
│   │   │               │       └── 📁 service
│   │   │               │           └── ☕ TutorService.java
│   │   │               ├── 📁 shared
│   │   │               │   ├── 📁 event
│   │   │               │   │   └── ☕ PaymentConfirmedEvent.java
│   │   │               │   ├── 📁 exception
│   │   │               │   │   ├── ☕ BusinessException.java
│   │   │               │   │   └── ☕ GlobalExceptionHandler.java
│   │   │               │   └── 📁 utils
│   │   │               │       └── ☕ DateUtils.java
│   │   │               └── ☕ MathmatchApplication.java
│   │   └── 📁 resources
│   │       ├── 📁 db
│   │       │   └── 📁 migration
│   │       │       ├── 📄 V1__create_auth_and_tutor_tables.sql
│   │       │       ├── 📄 V2__create_email_verification_tables.sql
│   │       │       ├── 📄 V3__create_availability_tables.sql
│   │       │       ├── 📄 V4__create_booking_tables.sql
│   │       │       ├── 📄 V5__create_payment_tables.sql
│   │       │       ├── 📄 V6__create_reviews_table.sql
│   │       │       ├── 📄 V7__create_chat_message_tables.sql
│   │       │       ├── 📄 V8__create_wallet_tables.sql
│   │       │       └── 📄 V9__create_invoice_tables.sql
│   │       ├── 📁 static
│   │       ├── 📁 templates
│   │       │   ├── 🌐 account-verification-template.html
│   │       │   ├── 🌐 booking-cancellation-template.html
│   │       │   ├── 🌐 class-reminder-template.html
│   │       │   ├── 🌐 password-reset-template.html
│   │       │   └── 🌐 payment-confirmation-template.html
│   │       ├── ⚙️ application-dev.yml
│   │       ├── ⚙️ application-hom.yml
│   │       ├── ⚙️ application-prod.yml
│   │       ├── ⚙️ application.yml
│   │       └── ⚙️ mathmatch-api.yml
│   └── 📁 test
│       └── 📁 java
│           ├── 📁 com
│           │   └── 📁 example
│           │       └── 📁 mathmatch
│           │           ├── 📁 modules
│           │           │   ├── 📁 auth
│           │           │   │   └── 📁 service
│           │           │   │       ├── ☕ AuthServiceIntegrationTest.java
│           │           │   │       └── ☕ AuthServiceTest.java
│           │           │   ├── 📁 booking
│           │           │   │   └── 📁 service
│           │           │   │       ├── ☕ BookingServiceIntegrationTest.java
│           │           │   │       ├── ☕ BookingServiceTest.java
│           │           │   │       └── ☕ MeetingLinkServiceTest.java
│           │           │   ├── 📁 communication
│           │           │   │   └── 📁 service
│           │           │   │       ├── ☕ ChatServiceIntegrationTest.java
│           │           │   │       └── ☕ ChatServiceTest.java
│           │           │   ├── 📁 payment
│           │           │   │   └── 📁 service
│           │           │   │       ├── ☕ InvoiceServiceIntegrationTest.java
│           │           │   │       ├── ☕ InvoiceServiceTest.java
│           │           │   │       ├── ☕ PaymentServiceIntegrationTest.java
│           │           │   │       ├── ☕ PaymentServiceTest.java
│           │           │   │       ├── ☕ WalletServiceIntegrationTest.java
│           │           │   │       └── ☕ WalletServiceTest.java
│           │           │   ├── 📁 review
│           │           │   │   └── 📁 service
│           │           │   │       ├── ☕ ReviewServiceIntegrationTest.java
│           │           │   │       └── ☕ ReviewServiceTest.java
│           │           │   └── 📁 tutor
│           │           │       └── 📁 service
│           │           │           ├── ☕ TutorServiceIntegrationTest.java
│           │           │           └── ☕ TutorServiceTest.java
│           │           └── ☕ MathmatchApplicationTests.java
│           └── 📁 resources
│               └── ⚙️ application-test.yml
├── 📁 uploads
├── ⚙️ .gitattributes
├── ⚙️ .gitignore
├── 🐳 Dockerfile
├── ⚙️ docker-compose.yml
├── 📄 mvnw
├── 📄 mvnw.cmd
└── ⚙️ pom.xml
```

### Próximo Passo

Gostaria que eu gerasse o **Diagrama Entidade-Relacionamento (DER)** detalhado visualmente ou os **Wireframes textuais** das telas mobile?
