package com.example.mathmatch.modules.auth.utils;

import com.example.mathmatch.modules.auth.model.User;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import java.security.Principal;

@Component
public class AuthHelper {

    public User extractUser(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof User) {
            return (User) authentication.getPrincipal();
        }
        throw new IllegalStateException("Usuário não autenticado ou tipo de principal inválido (REST)");
    }

    public User extractUser(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken) {
            UsernamePasswordAuthenticationToken token = (UsernamePasswordAuthenticationToken) principal;
            if (token.getPrincipal() instanceof User) {
                return (User) token.getPrincipal();
            }
        }
        throw new IllegalStateException("Erro de autenticação no WebSocket");
    }
}