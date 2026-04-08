package com.example.mathmatch.shared.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private GlobalExceptionHandler handler;
    private HttpServletRequest request;

    @BeforeEach
    void setUp() {
        handler = new GlobalExceptionHandler();
        request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/test");
    }

    @Test
    void handleValidation_shouldReturn400WithFieldMessages() {
        var bindingResult = new BeanPropertyBindingResult(new Object(), "dto");
        bindingResult.addError(new FieldError("dto", "phone", "O telefone é obrigatório"));

        var ex = new MethodArgumentNotValidException(null, bindingResult);

        var response = handler.handleValidation(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(400);
        assertThat(response.getBody().error()).isEqualTo("Erro de validação");
        assertThat(response.getBody().message()).contains("phone: O telefone é obrigatório");
        assertThat(response.getBody().path()).isEqualTo("/api/v1/test");
    }

    @Test
    void handleValidation_multipleFields_shouldJoinWithSemicolon() {
        var bindingResult = new BeanPropertyBindingResult(new Object(), "dto");
        bindingResult.addError(new FieldError("dto", "phone", "O telefone é obrigatório"));
        bindingResult.addError(new FieldError("dto", "name", "O nome é obrigatório"));

        var ex = new MethodArgumentNotValidException(null, bindingResult);

        var response = handler.handleValidation(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).contains("phone: O telefone é obrigatório");
        assertThat(response.getBody().message()).contains("name: O nome é obrigatório");
        assertThat(response.getBody().message()).contains("; ");
    }

    @Test
    void handleAccessDenied_shouldReturn403() {
        var ex = new AccessDeniedException("Access is denied");

        var response = handler.handleAccessDenied(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(403);
        assertThat(response.getBody().error()).isEqualTo("Acesso negado");
        assertThat(response.getBody().message()).isEqualTo("Você não tem permissão para acessar este recurso.");
        assertThat(response.getBody().path()).isEqualTo("/api/v1/test");
    }

    @Test
    void handleGenericException_shouldReturn500() {
        var ex = new RuntimeException("algo inesperado");

        var response = handler.handleGenericException(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().status()).isEqualTo(500);
        assertThat(response.getBody().error()).isEqualTo("Erro interno do servidor");
    }
}
