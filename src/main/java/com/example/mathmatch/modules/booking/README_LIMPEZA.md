# Documentação da Arquitetura MathMatch

## 5. Serviço de Limpeza de agendamento pendente
O "Gari" que remove reservas não pagas a cada 5 minutos.

```mermaid
graph LR
    Clock((Relógio 5min)) -->|Trigger| CleanupService
    
    CleanupService -->|1. Busca| Query[PENDING & < 15min atrás]
    Query --> BookingRepo[(Booking DB)]
    
    BookingRepo --> Found{Achou?}
    Found -- Sim --> Cancel[Cancela Reserva & Libera Slot]
    Cancel --> Save[Salva no Banco]
    
