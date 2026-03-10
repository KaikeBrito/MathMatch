package com.example.mathmatch.config.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {
    int requests();           // Quantidade de requisições permitidas
    int windowInSeconds();    // Janela de tempo em segundos
}