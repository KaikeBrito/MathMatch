package com.example.mathmatch.modules.communication.controller;

import com.example.mathmatch.modules.auth.model.User;
import com.example.mathmatch.modules.communication.dto.ChatMessageDTO;
import com.example.mathmatch.modules.communication.model.ChatMessage;
import com.example.mathmatch.modules.communication.service.ChatService;

import io.swagger.v3.oas.annotations.parameters.RequestBody;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequiredArgsConstructor
@Slf4j
public class ChatController {

    private final SimpMessagingTemplate messagingTemplate;
    private final ChatService chatService;
    
    /**
     * Endpoint REST para envio de mensagem (Fallback e Documentação).
     * URL: POST /api/v1/messages
     */
    @PostMapping("/api/v1/messages")
    public ResponseEntity<ChatMessage> sendMessage(
            @RequestBody @Valid ChatMessageDTO chatMessageDTO,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();
        
        chatMessageDTO.setSenderId(currentUser.getId());

        ChatMessage savedMsg = chatService.saveMessage(chatMessageDTO);

        messagingTemplate.convertAndSendToUser(
                savedMsg.getRecipientId().toString(), 
                "/queue/messages",                      
                savedMsg                               
        );

        return ResponseEntity.ok(savedMsg);
    }
    
    /**
     * Endpoint STOMP para receber mensagens (Tempo Real).
     * O Frontend envia para: /app/chat
     */
    @MessageMapping("/chat")
    public void processMessage(@Payload ChatMessageDTO chatMessage) {
        ChatMessage savedMsg = chatService.saveMessage(chatMessage);

        messagingTemplate.convertAndSendToUser(
                savedMsg.getRecipientId().toString(), 
                "/queue/messages",                    
                savedMsg                              
        );

        messagingTemplate.convertAndSendToUser(
                savedMsg.getSenderId().toString(),
                "/queue/messages",
                savedMsg
        );
        
        log.debug("📨 [CHAT] {} -> {}: {} (Id: {})", 
                savedMsg.getSenderId(), 
                savedMsg.getRecipientId(), 
                savedMsg.getContent(),
                savedMsg.getId());
    }

    /**
     * Carrega o histórico ao abrir a conversa (REST).
     * URL: GET /api/v1/messages/{recipientId}?page=0&size=20
     * * MUDANÇA DE SEGURANÇA: Removemos o senderId da URL. 
     * O sistema pega o ID do usuário logado via Token JWT.
     */
    @GetMapping("/api/v1/messages/{recipientId}")
    public ResponseEntity<Page<ChatMessage>> getChatHistory(
            @PathVariable UUID recipientId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication
    ) {
        User currentUser = (User) authentication.getPrincipal();
        
        Pageable pageable = PageRequest.of(page, size, Sort.by("timestamp").descending());
        
        return ResponseEntity.ok(
            chatService.getChatHistory(currentUser.getId(), recipientId, pageable)
        );
    }
}