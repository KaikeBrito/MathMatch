package com.example.mathmatch.modules.communication.repository;

import com.example.mathmatch.modules.communication.model.ChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ChatRepository extends JpaRepository<ChatMessage, UUID> {

    /**
     * Busca as mensagens trocadas entre dois usuários (User A -> User B OU User B -> User A).
     * Ordena pelas mais recentes.
     */
    @Query("""
        SELECT m FROM ChatMessage m 
        WHERE (m.senderId = :user1 AND m.recipientId = :user2) 
           OR (m.senderId = :user2 AND m.recipientId = :user1)
        ORDER BY m.sentAt DESC
    """)
    Page<ChatMessage> findChatHistory(@Param("user1") UUID user1, @Param("user2") UUID user2, Pageable pageable);

    /**
     * Marca como lidas todas as mensagens que eu (recipient) recebi do outro (sender).
     */
    @Modifying
    @Query("UPDATE ChatMessage m SET m.isRead = true WHERE m.recipientId = :recipientId AND m.senderId = :senderId AND m.isRead = false")
    int markAsRead(@Param("recipientId") UUID recipientId, @Param("senderId") UUID senderId);
}