package com.example.mathmatch.modules.communication.service;

import com.example.mathmatch.modules.booking.repository.BookingRepository;
import com.example.mathmatch.modules.communication.dto.ChatMessageDTO;
import com.example.mathmatch.modules.communication.model.ChatMessage;
import com.example.mathmatch.modules.communication.repository.ChatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class ChatService {

    private final ChatRepository chatRepository;
    private final BookingRepository bookingRepository; 

    @Transactional
    @CacheEvict(value = "chat-history", key = "T(java.lang.Math).min(#dto.senderId.hashCode(), #dto.recipientId.hashCode()) + '-' + T(java.lang.Math).max(#dto.senderId.hashCode(), #dto.recipientId.hashCode())")
    public ChatMessage saveMessage(ChatMessageDTO dto) {
        if (dto.getSenderId().equals(dto.getRecipientId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não pode enviar para si mesmo.");
        }

        boolean hasConnection = bookingRepository.existsByStudentAndTutor(dto.getSenderId(), dto.getRecipientId()) 
                             || bookingRepository.existsByStudentAndTutor(dto.getRecipientId(), dto.getSenderId());
        
        if (!hasConnection) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chat permitido apenas com booking ativo.");
        }

        ChatMessage message = ChatMessage.builder()
                .senderId(dto.getSenderId())
                .recipientId(dto.getRecipientId())
                .content(dto.getContent())
                .sentAt(LocalDateTime.now())
                .isRead(false)
                .build();

        return chatRepository.save(message);
    }

    @Transactional(readOnly = true)
    @Cacheable(
        value = "chat-history", 
        key = "T(java.lang.Math).min(#requestingUser.hashCode(), #otherUserId.hashCode()) + '-' + T(java.lang.Math).max(#requestingUser.hashCode(), #otherUserId.hashCode())",
        condition = "#pageable.pageNumber == 0" 
    )
    public Page<ChatMessage> getChatHistory(UUID requestingUser, UUID otherUserId, Pageable pageable) {
        return chatRepository.findChatHistory(requestingUser, otherUserId, pageable);
    }

    @Transactional
    @CacheEvict(value = "chat-history", allEntries = true) 
    public void markMessagesAsRead(UUID readerId, UUID senderId) {
        chatRepository.markAsRead(readerId, senderId);
    }
}