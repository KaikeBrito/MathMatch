package com.example.mathmatch.modules.communication.service;

import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.auth.repository.UserRepository;
import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.communication.dto.ChatMessageDTO;
import com.example.mathmatch.modules.communication.model.ChatMessage;
import com.example.mathmatch.modules.communication.repository.ChatRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {

    private final ChatRepository chatRepository;
    private final BookingRepository bookingRepository; 
    private final UserRepository userRepository;
    /**
     * Salva a mensagem e limpa o cache da conversa específica.
     * A chave do cache é gerada combinando os HashCodes dos IDs, garantindo que
     * a conversa "A -> B" e "B -> A" compartilhem o mesmo cache.
     */
    @Transactional
    @CacheEvict(
        value = "chat-history", 
        key = "T(java.lang.Math).min(#currentUser.hashCode(), #dto.recipientId.hashCode()) + '-' + T(java.lang.Math).max(#currentUser.hashCode(), #dto.recipientId.hashCode())"
    )
    public ChatMessage saveMessage(UUID currentUser, ChatMessageDTO dto) {
        
    	User senderRef = userRepository.getReferenceById(currentUser);
    	User recipientRef = userRepository.getReferenceById(dto.getRecipientId());
    	
        if (currentUser.equals(dto.getRecipientId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não é possível enviar mensagens para si mesmo.");
        }

        boolean allowed = bookingRepository.hasActiveInteraction(currentUser, dto.getRecipientId());
        
        if (!allowed) {
            log.warn("⛔ Tentativa de chat sem booking válido. User: {} -> Target: {}", currentUser, dto.getRecipientId());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, 
                "O chat só está disponível para usuários com agendamentos ativos ou recentes.");
        }
        
        ChatMessage message = ChatMessage.builder()
        		.sender(senderRef) 
                .recipient(recipientRef)
                .content(dto.getContent())
                .sentAt(LocalDateTime.now())
                .isRead(false)
                .build();

        return chatRepository.save(message);
    }

    /**
     * Recupera histórico com Cache.
     * Cacheia apenas a primeira página (pageNumber == 0) para performance instantânea ao abrir o chat.
     */
    @Transactional(readOnly = true)
    @Cacheable(
        value = "chat-history", 
        key = "T(java.lang.Math).min(#requestingUser.hashCode(), #otherUserId.hashCode()) + '-' + T(java.lang.Math).max(#requestingUser.hashCode(), #otherUserId.hashCode())",
        condition = "#pageable.pageNumber == 0" 
    )
    public Page<ChatMessage> getChatHistory(UUID requestingUser, UUID otherUserId, Pageable pageable) {
        return chatRepository.findChatHistory(requestingUser, otherUserId, pageable);
    }

    /**
     * Marca mensagens como lidas e invalida o cache para refletir a mudança de status.
     */
    @Transactional
    @CacheEvict(
        value = "chat-history", 
        key = "T(java.lang.Math).min(#readerId.hashCode(), #senderId.hashCode()) + '-' + T(java.lang.Math).max(#readerId.hashCode(), #senderId.hashCode())"
    ) 
    public void markMessagesAsRead(UUID readerId, UUID senderId) {
        chatRepository.markAsRead(readerId, senderId);
    }
}