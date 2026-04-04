# Documentação da Arquitetura MathMatch

## 3. Agendamento
Responsável por criar o agendamento de aluno e professor.

```mermaid
graph TD
    Student([Aluno]) -->|1. Agendar POST /bookings| BookingController
    
    subgraph "Módulo Booking"
        BookingController --> BookingService
        BookingService -->|2. Busca Slot| SlotRepo[(Availability DB)]
        
        SlotRepo --> CheckStatus{Livre?}
        CheckStatus -- Não --> Error[Erro 409]
        
        CheckStatus -- Sim --> Atomic[3. Transação Atômica]
        
        subgraph "Transação Blindada"
            Atomic --> Lock[3.1 Slot.setBooked TRUE]
            Lock --> Save[3.2 SaveAndFlush]
            Save --> Snapshot[3.3 Snapshot Preço]
            Snapshot --> Create[3.4 Cria Booking PENDING]
        end
        
        Create --> BookingRepo[(Booking DB)]
    end
    
    BookingRepo --> Student
    style Student fill:#ADD8E6,stroke:#333
