# Documentação da Arquitetura MathMatch

## 2. Serviço Tutor - Professor
Responsável por criar e gerenciar as novas informações do professor (enriquecimento de dados para validação da conta).

```mermaid
graph LR
    Tutor([Professor]) -->|1. Cria Horário POST /availability| TutorController
    
    subgraph "Módulo Tutor"
        TutorController --> TutorService
        TutorService -->|2. Valida Datas| Logic[Lógica: Fim > Início & Futuro]
        
        Logic -->|OK| CheckOverlap{3. Existe Conflito?}
        
        CheckOverlap -- Sim --> Conflict[Erro 409: Horário Ocupado]
        
        CheckOverlap -- Não --> CreateSlot[4. Cria AvailabilitySlot]
        CreateSlot -->|isBooked = FALSE| SlotRepo[(Availability DB)]
    end
    
    Conflict --> Tutor
    SlotRepo --> Tutor
    
