package com.example.mathmatch.modules.payment.repository;

import com.example.mathmatch.modules.payment.model.WalletTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, UUID> {

    /**
     * Busca o histórico de transações de um tutor.
     * * Estratégia:
     * - Filtra pelo ID do Tutor.
     * - Ordena por 'createdAt' DESC (do mais recente para o mais antigo).
     * - Suporta Paginação (Pageable) para não carregar milhares de linhas de uma vez.
     */
    Page<WalletTransaction> findAllByTutorIdOrderByCreatedAtDesc(UUID tutorId, Pageable pageable);
}