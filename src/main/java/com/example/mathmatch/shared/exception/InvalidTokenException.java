package com.example.mathmatch.shared.exception;

/**
 * Token de recuperação de senha inválido ou expirado.
 */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }
}
