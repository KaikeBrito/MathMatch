package com.example.mathmatch.modules.payment.repository;

import com.example.mathmatch.modules.payment.model.BankAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface BankAccountRepository extends JpaRepository<BankAccount, UUID> {

    /**
     * Busca a conta bancária vinculada a um Tutor específico.
     * Útil para validar se o tutor já cadastrou chave PIX antes de sacar.
     */
    Optional<BankAccount> findByTutorId(UUID tutorId);

    /**
     * Verifica se uma chave PIX já existe no sistema.
     * Boa prática para evitar que dois tutores usem a mesma chave (prevenção de fraude/erro).
     */
    boolean existsByPixKey(String pixKey);
}