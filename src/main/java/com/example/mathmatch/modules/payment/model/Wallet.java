package com.example.mathmatch.modules.payment.model;

import java.time.LocalDateTime;

import java.util.UUID;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import com.example.mathmatch.modules.payment.enums.WalletGatewayStatus;
import com.example.mathmatch.modules.payment.enums.WalletStatus;
import com.example.mathmatch.modules.tutor.model.TutorProfile;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;


@Entity
@Table(name = "wallets")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Wallet {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /**
     * Relacionamento One-to-One: Um Tutor possui exatamente uma Carteira.
     * 'unique = true' garante integridade no banco de dados.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tutor_id", nullable = false, unique = true)
    private TutorProfile tutor;

    /**
     * Saldo atual armazenado em CENTAVOS (Integer).
     * Ex: R$ 50,00 é salvo como 5000.
     * Evita problemas de arredondamento de ponto flutuante (IEEE 754).
     */
    @Column(nullable = false)
    @Builder.Default
    private Integer balanceCents = 0;

    @Enumerated(EnumType.STRING) // CORREÇÃO: Usar Enum, não String
    private WalletGatewayStatus gatewayStatus;
    
    private String gatewayAccountId;
    
    /**
     * Moeda da carteira (Preparado para expansão internacional).
     * Default: "BRL".
     */
    @Column(length = 3, nullable = false)
    @Builder.Default
    private String currency = "BRL";

    /**
     * Status da carteira para Compliance.
     * Permite bloquear saques em caso de suspeita de fraude.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private WalletStatus status = WalletStatus.ACTIVE;

    /**
     * 🛡️ Optimistic Locking (Bloqueio Otimista).
     * Se duas transações tentarem atualizar o saldo ao mesmo tempo,
     * o Hibernate verifica se a versão mudou. Se mudou, lança exceção.
     * Essencial para sistemas financeiros.
     */
    @Version
    private Long version;

    /**
     * Auditoria: Data de criação do registro.
     */
    @CreationTimestamp
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /**
     * Auditoria: Data da última movimentação/alteração.
     */
    @UpdateTimestamp
    @Column(nullable = false)
    private LocalDateTime updatedAt;

    public void deposit(Integer amount) {
        if (this.status != WalletStatus.ACTIVE) {
            throw new IllegalStateException("Carteira não está ativa para depósitos.");
        }
        if (amount == null || amount <= 0) {
            throw new IllegalArgumentException("Valor de depósito inválido.");
        }
        this.balanceCents += amount;
    }

    public void withdraw(Integer amount) {
        if (this.status != WalletStatus.ACTIVE) {
            throw new IllegalStateException("Carteira bloqueada. Contate o suporte.");
        }
        if (amount == null || amount <= 0) {
            throw new IllegalArgumentException("Valor de saque inválido.");
        }
        if (this.balanceCents < amount) {
            throw new IllegalStateException("Saldo insuficiente.");
        }
        this.balanceCents -= amount;
    }
}
