```markdown
<div align="center">
  
# 🧮 MathMatch

**Plataforma de Ensino Descentralizada | Match entre Alunos e Tutores**

[![Quality Gate Status](https://img.shields.io/badge/Quality%20Gate-Passed-success?style=for-the-badge&logo=sonarqube)](https://sonarcloud.io/)
[![Coverage](https://img.shields.io/badge/Coverage-%3E80%25-success?style=for-the-badge&logo=jest)](https://sonarcloud.io/)
[![Java 17](https://img.shields.io/badge/Java-17+-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)]()
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.x-6DB33F?style=for-the-badge&logo=spring&logoColor=white)]()
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15+-336791?style=for-the-badge&logo=postgresql&logoColor=white)]()
[![Redis](https://img.shields.io/badge/Redis-Streams-DC382D?style=for-the-badge&logo=redis&logoColor=white)]()
[![Docker](https://img.shields.io/badge/Docker-Enabled-2496ED?style=for-the-badge&logo=docker&logoColor=white)]()

</div>

---

## 🎯 Visão Geral do Produto

O **MathMatch** é o core backend de uma plataforma digital projetada para democratizar o ensino personalizado. O sistema atua como o motor inteligente que conecta alunos buscando reforço escolar a tutores especializados.

O fluxo de negócio abrange desde a pesquisa de tutores no catálogo, agendamento de horários (*Availability Slots*), até o onboarding financeiro, processamento de pagamentos com *Split* automatizado e a liberação de links de videoaulas em tempo real. Tudo isso garantindo zero atrito (frictionless) na jornada do usuário.

---

## 🏗️ Arquitetura do Sistema

O projeto foi construído sob o padrão de **Monolito Modular**, garantindo a velocidade de desenvolvimento de um monólito, mas com as fronteiras de domínio estritamente definidas (preparado para uma futura extração para microsserviços, se necessário).

- **Clean Code & SOLID:** Responsabilidades segregadas rigorosamente. Serviços de domínio não conhecem detalhes de infraestrutura.
- **Injeção de Dependências:** Uso exclusivo de injeção via construtor (Lombok `@RequiredArgsConstructor`), evitando `Field Injection` e facilitando a testabilidade.
- **Tratamento Global de Exceções (RFC 7807):** Exceções customizadas (`PaymentGatewayException`, `FileStorageException`) interceptadas via `@ControllerAdvice`, garantindo respostas padronizadas e preservando as *stack traces* para observabilidade.
- **Resolução de Proxy (Spring AOP):** Utilização moderna da interface `ObjectProvider` para contornar problemas de *Self-Invocation* em transações (`@Transactional`) sem gerar dependências circulares.

---

## 🗄️ Modelagem de Dados

A arquitetura de dados foi desenhada em PostgreSQL com conformidade ACID, separando perfeitamente o domínio transacional do domínio financeiro.

### Diagrama de Entidade-Relacionamento (DER)

```mermaid
erDiagram
    USERS {
        uuid id PK
        character_varying name
        character_varying email
        character_varying cpf
        character_varying role
        boolean active
        timestamp created_at
    }

    TUTOR_PROFILES {
        uuid user_id PK "FK"
        integer hourly_rate_cents
        double_precision average_rating
        integer review_count
        boolean verified
    }

    SUBJECTS {
        uuid id PK
        character_varying name
    }

    TUTORS_SUBJECTS_ASSOCIATION {
        uuid tutor_id FK
        uuid subject_id FK
    }

    AVAILABILITY_SLOTS {
        uuid id PK
        timestamp start_time
        timestamp end_time
        boolean is_booked
        uuid tutor_id FK
    }

    BOOKINGS {
        uuid id PK
        character_varying status
        integer price_at_booking_cents
        character_varying meeting_url
        uuid student_id FK
        uuid tutor_id FK
        uuid slot_id FK
    }

    PAYMENTS {
        uuid id PK
        integer gross_amount_cents
        integer net_amount_cents
        integer platform_fee_cents
        character_varying status
        character_varying external_reference
        uuid booking_id FK
    }

    WALLETS {
        uuid id PK
        integer balance_cents
        character_varying gateway_account_id
        character_varying gateway_status
        uuid tutor_id FK
    }

    WALLET_TRANSACTIONS {
        uuid id PK
        integer amount_cents
        character_varying type
        character_varying status
        uuid tutor_id FK
    }

    INVOICES {
        uuid id PK
        integer amount_cents
        character_varying status
        uuid payment_id FK
    }

    BANK_ACCOUNTS {
        uuid id PK
        character_varying pix_key
        uuid tutor_id FK
    }

    REVIEWS {
        uuid id PK
        integer rating
        character_varying comment
        uuid booking_id FK
    }

    CHAT_MESSAGES {
        uuid id PK
        character_varying content
        uuid booking_id FK
        uuid sender_id FK
        uuid recipient_id FK
    }

    %% Relacionamentos
    USERS ||--o| TUTOR_PROFILES : "1:1 (Perfil)"
    USERS ||--o{ BOOKINGS : "1:N (Como Aluno)"
    USERS ||--o{ CHAT_MESSAGES : "1:N (Remetente/Destinatário)"
    
    TUTOR_PROFILES ||--o{ AVAILABILITY_SLOTS : "1:N (Horários)"
    TUTOR_PROFILES ||--o{ BOOKINGS : "1:N (Como Tutor)"
    TUTOR_PROFILES ||--o| WALLETS : "1:1 (Carteira Digital)"
    TUTOR_PROFILES ||--o{ WALLET_TRANSACTIONS : "1:N (Extrato)"
    TUTOR_PROFILES ||--o| BANK_ACCOUNTS : "1:1 (Bancário)"
    
    SUBJECTS ||--o{ TUTORS_SUBJECTS_ASSOCIATION : "1:N"
    TUTOR_PROFILES ||--o{ TUTORS_SUBJECTS_ASSOCIATION : "1:N"

    AVAILABILITY_SLOTS ||--o| BOOKINGS : "1:1 (Reserva)"
    BOOKINGS ||--o| PAYMENTS : "1:1 (Gera Pagamento)"
    BOOKINGS ||--o| REVIEWS : "1:1 (Avaliação)"
    BOOKINGS ||--o{ CHAT_MESSAGES : "1:N (Log de Chat)"
    
    PAYMENTS ||--o| INVOICES : "1:1 (Nota Fiscal)"

```

### Explicação dos Domínios

* **👤 Domínio de Usuário:** Herança lógica onde um `User` pode ter um `TutorProfile`. Gestão de matérias cruzada com a tabela `Subjects`.
* **📅 Domínio de Agendamento:** Gestão rigorosa de concorrência. `Availability_Slots` travam a agenda, culminando na geração de `Bookings` imutáveis contendo o snapshot do preço.
* **💰 Domínio Financeiro:** O ecossistema de pagamentos (`Payments`, `Invoices`) alimenta subcontas na plataforma geridas por `Wallets` e auditadas através de `Wallet_Transactions`.

---

## 🔌 Integrações e Componentes Críticos

### 1. Gateway de Pagamentos Asaas (Split & Webhooks)

Implementação de ponta a ponta para gestão financeira:

* **KYC / Onboarding:** Fail-fast strategy para criação de subcontas.
* **Transações e Split Automático:** Pagamentos processados via PIX, onde o valor bruto é fatiado de forma transparente entre o `tutor` e a taxa da plataforma (Platform Fee).
* **Segurança de Webhooks:** O `WebhookController` utiliza assinatura criptográfica **HMAC SHA-256** para validar a autenticidade dos eventos disparados pelo Asaas.

### 2. File Storage Seguro (Mitigação CWE-22)

O upload de imagens e avatares utiliza um sistema de arquivos local reforçado contra ataques de **Path Traversal**:

* Exclusão da dependência dos nomes originais dos arquivos (geração de `UUID`s no server-side).
* Implementação de uma *Whitelist* por Expressão Regular limitando extensões a `jpg`, `png` e `pdf`.

### 3. Mensageria Assíncrona com Redis Streams

Para garantir que a jornada do usuário não seja impactada por latência de rede externa, o envio de notificações (Emails de confirmação, links de aula, redefinição de senha) é delegado ao **Redis Streams** de forma não-bloqueante via *Publishers* e *Consumers*.

---

## 🧪 Engenharia de Qualidade (QA) e Segurança

O projeto atende a rigorosos critérios de qualidade de software de nível *Enterprise*, validados continuamente via CI/CD.

* **🛡️ SonarQube & SonarCloud (Quality Gate Passed):** O projeto conquistou a marca de **0 Vulnerabilidades**, **0 Bugs**, eliminação massiva de *Code Smells* e cumprimento do rigoroso requisito de `Coverage on New Code > 80%`.
* **🧪 Testes Unitários de Alta Precisão:** Suítes de testes isolados usando **Mockito**, com destaque para o emprego de `ArgumentCaptors` para assegurar a integridade dos dados trafegados nas filas assíncronas e integração com gateways.
* **📦 Testes de Integração com Testcontainers:** Abandono do uso de bancos H2 em memória. Nossos testes levantam contêineres Docker efêmeros do **PostgreSQL** e **Redis**, garantindo que as asserções reflitam o ambiente produtivo com 100% de fidelidade.
* **📂 Segurança em Testes de I/O:** Aplicação da anotação `@TempDir` do JUnit 5 para garantir a volatilidade e isolamento na validação das lógicas de upload/deleção de arquivos.

---

<div align="center">
<i>Construído com excelência arquitetural para escalar.</i>
</div>

```

```
