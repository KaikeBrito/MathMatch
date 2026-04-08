package com.example.mathmatch.modules.communication.service;

import java.time.LocalDateTime;
import java.util.UUID;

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
    /** Salva a mensagem. */
    @Transactional
    public ChatMessage saveMessage(UUID currentUser, ChatMessageDTO dto) {
        
    	User senderRef = userRepository.getReferenceById(currentUser);
    	User recipientRef = userRepository.getReferenceById(dto.recipientId());
    	
        if (currentUser.equals(dto.recipientId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não é possível enviar mensagens para si mesmo.");
        }

        boolean allowed = bookingRepository.hasActiveInteraction(currentUser, dto.recipientId());
        
        if (!allowed) {
            log.warn("⛔ Tentativa de chat sem booking válido. User: {} -> Target: {}", currentUser, dto.recipientId());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, 
                "O chat só está disponível para usuários com agendamentos ativos ou recentes.");
        }
        
        ChatMessage message = ChatMessage.builder()
        		.sender(senderRef) 
                .recipient(recipientRef)
                .content(dto.content())
                .sentAt(LocalDateTime.now())
                .isRead(false)
                .build();

        return chatRepository.save(message);
    }

    /** Histórico paginado entre dois usuários (não cacheado: {@code Page} e Redis/Jackson 2 não combinam com Spring Data 4). */
    @Transactional(readOnly = true)
    public Page<ChatMessage> getChatHistory(UUID requestingUser, UUID otherUserId, Pageable pageable) {
        return chatRepository.findChatHistory(requestingUser, otherUserId, pageable);
    }

    @Transactional
    public void markMessagesAsRead(UUID readerId, UUID senderId) {
        chatRepository.markAsRead(readerId, senderId);
    }
}