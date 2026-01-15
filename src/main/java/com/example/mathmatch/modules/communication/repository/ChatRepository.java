package com.example.mathmatch.modules.communication.repository;

import com.example.mathmatch.modules.communication.model.ChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ChatRepository extends JpaRepository<ChatMessage, UUID> {

    /**
     * Busca mensagens trocadas entre dois usuários (User1 -> User2 OU User2 -> User1).
     * CORREÇÃO: Usamos m.sender.id e m.recipient.id para acessar o UUID dentro do objeto User.
     */
    @Query("SELECT m FROM ChatMessage m WHERE " +
           "(m.sender.id = :user1 AND m.recipient.id = :user2) OR " +
           "(m.sender.id = :user2 AND m.recipient.id = :user1)")
    Page<ChatMessage> findChatHistory(@Param("user1") UUID user1, @Param("user2") UUID user2, Pageable pageable);

    /**
     * Marca como lidas as mensagens onde:
     * - O destinatário é quem está lendo (:recipientId)
     * - O remetente é a outra pessoa (:senderId)
     * CORREÇÃO: Atualizado para m.recipient.id e m.sender.id
     */
    @Modifying
    @Query("UPDATE ChatMessage m SET m.isRead = true WHERE m.recipient.id = :recipientId AND m.sender.id = :senderId AND m.isRead = false")
    void markAsRead(@Param("recipientId") UUID recipientId, @Param("senderId") UUID senderId);
}