package com.example.mathmatch.shared.exception;

import java.time.LocalDateTime;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;

@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * Captura erro de arquivo não encontrado (404)
     */
    @ExceptionHandler(MyFileNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleFileNotFound(MyFileNotFoundException ex, HttpServletRequest request) {
        log.warn("🔍 Arquivo solicitado não existe: {}", ex.getMessage());
        return buildResponse(HttpStatus.NOT_FOUND, "Arquivo não encontrado", ex.getMessage(), request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFound(ResourceNotFoundException ex, HttpServletRequest request) {
        log.warn("🔍 Recurso não encontrado: {}", ex.getMessage());
        return buildResponse(HttpStatus.NOT_FOUND, "Recurso não encontrado", ex.getMessage(), request);
    }

    /**
     * Captura erros de lógica de armazenamento ou Path Traversal (400)
     */
    @ExceptionHandler(FileStorageException.class)
    public ResponseEntity<ErrorResponse> handleFileStorage(FileStorageException ex, HttpServletRequest request) {
        log.error("❌ Erro de armazenamento de arquivo: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, "Erro no processamento de arquivo", ex.getMessage(), request);
    }

    /**
     * Captura erros de argumentos inválidos (ex: dados KYC faltando)
     */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleIllegalArgument(IllegalArgumentException ex, HttpServletRequest request) {
        log.warn("⚠️ Argumento inválido: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, "Requisição inválida", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidTokenException.class)
    public ResponseEntity<ErrorResponse> handleInvalidToken(InvalidTokenException ex, HttpServletRequest request) {
        log.warn("⚠️ Token inválido ou expirado: {}", ex.getMessage());
        return buildResponse(HttpStatus.BAD_REQUEST, "Token inválido", ex.getMessage(), request);
    }

    /**
     * Fallback para qualquer outro erro não mapeado (500)
     * Importante para o Sonar não reclamar de erros genéricos soltos.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGenericException(Exception ex, HttpServletRequest request) {
        log.error("🔥 Erro interno não esperado: ", ex);
        return buildResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno do servidor", 
                             "Ocorreu um erro inesperado. Tente novamente mais tarde.", request);
    }
    
    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<Object> handleBadCredentials(BadCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "E-mail ou senha incorretos"));
    }

    private ResponseEntity<ErrorResponse> buildResponse(HttpStatus status, String error, String message, HttpServletRequest request) {
        ErrorResponse response = new ErrorResponse(
                LocalDateTime.now(),
                status.value(),
                error,
                message,
                request.getRequestURI()
        );
        return ResponseEntity.status(status).body(response);
    }
}