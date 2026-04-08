package com.example.mathmatch.shared.exception;

import java.util.Set;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

import com.example.mathmatch.modules.payment.exceptions.PaymentGatewayException;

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

    @Test
    void handleBadCredentials_shouldReturn401WithErrorResponseBody() {
        var response = handler.handleBadCredentials(new BadCredentialsException("bad"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(response.getBody().message()).isEqualTo("E-mail ou senha incorretos.");
    }

    @Test
    void handleUnreadable_shouldReturn400() {
        var ex = mock(HttpMessageNotReadableException.class);
        when(ex.getMessage()).thenReturn("Unexpected char");

        var response = handler.handleUnreadable(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().error()).isEqualTo("Requisição malformada");
    }

    @Test
    void handleTypeMismatch_shouldReturn400() {
        var ex = mock(MethodArgumentTypeMismatchException.class);
        when(ex.getName()).thenReturn("bookingId");
        when(ex.getValue()).thenReturn("not-uuid");

        var response = handler.handleTypeMismatch(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).contains("bookingId");
        assertThat(response.getBody().message()).contains("not-uuid");
    }

    @Test
    void handleConstraintViolation_shouldJoinViolations() {
        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> v1 = mock(ConstraintViolation.class);
        Path p1 = mock(Path.class);
        when(p1.toString()).thenReturn("email");
        when(v1.getPropertyPath()).thenReturn(p1);
        when(v1.getMessage()).thenReturn("inválido");

        var ex = new ConstraintViolationException(Set.of(v1));

        var response = handler.handleConstraintViolation(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).contains("email: inválido");
    }

    @Test
    void handleDataIntegrity_shouldReturn409() {
        var ex = new DataIntegrityViolationException("dup", new RuntimeException("uk_booking"));

        var response = handler.handleDataIntegrity(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().error()).isEqualTo("Conflito de dados");
    }

    @Test
    void handlePaymentGateway_shouldReturn502() {
        var response = handler.handlePaymentGateway(new PaymentGatewayException("timeout"), request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        assertThat(response.getBody().message()).isEqualTo("timeout");
    }

    @Test
    void handleResponseStatus_shouldMirrorStatusAndReason() {
        var ex = new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "custom");

        var response = handler.handleResponseStatus(ex, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);
        assertThat(response.getBody().message()).isEqualTo("custom");
    }
}
