package com.example.mathmatch.modules.payment.repository;

import com.example.mathmatch.modules.payment.model.Wallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    /**
     * Busca a carteira de um tutor (Leitura simples).
     * Usado para exibir o saldo na tela (GET).
     */
    Optional<Wallet> findByTutorId(UUID tutorId);

    /**
     * 🔒 Busca a carteira com PESSIMISTIC WRITE LOCK.
     * * O que isso faz:
     * - "Trava" a linha dessa carteira no banco de dados.
     * - Nenhuma outra transação pode ler ou escrever nessa carteira até que esta termine.
     * * Uso Obrigatório: No método de SAQUE (Withdraw) e DEPÓSITO (Webhook) para evitar
     * que o saldo seja alterado por dois processos ao mesmo tempo.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.tutor.id = :tutorId")
    Optional<Wallet> findByTutorIdWithLock(@Param("tutorId") UUID tutorId);
    
    Optional<Wallet> findByGatewayAccountId(String gatewayAccountId);
}