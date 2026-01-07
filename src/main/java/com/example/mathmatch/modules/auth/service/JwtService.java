package com.example.mathmatch.modules.auth.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import java.security.Key;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Serviço responsável pela manipulação de Tokens JWT (JSON Web Token).
 * Funcionalidades principais:
 * 1. Geração (Assinatura) de tokens para usuários autenticados.
 * 2. Extração de dados (Claims) de tokens recebidos.
 * 3. Validação de integridade e tempo de expiração.
 */
@Service
public class JwtService {

    @Value("${application.security.jwt.secret-key}")
    private String secretKey;

    @Value("${application.security.jwt.expiration-seconds}")
    private Long jwtExpiration;

    /**
     * Extrai o "username" (ou email) do token.
     * O Spring Security usa isso para carregar o UserDetails e verificar a autenticação.
     */
    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    /**
     * Método genérico para extrair qualquer dado (Claim) do token.
     * Utiliza Programação Funcional para flexibilidade.
     * * @param claimsResolver Função que define qual dado extrair (ex: data de expiração, sujeito, etc).
     */
    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    /**
     * Gera um token simples apenas com os dados do usuário, sem claims extras manuais.
     */
    public String generateToken(UserDetails userDetails) {
        return generateToken(new HashMap<>(), userDetails);
    }

    /**
     * Gera o token assinado injetando "Claims" (dados) adicionais.
     * Aqui nós injetamos as ROLES (permissões) para que o frontend ou outros serviços
     * saibam o que o usuário pode fazer sem consultar o banco novamente.
     */
    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return buildToken(extraClaims, userDetails, jwtExpiration * 1000); 
    }

    /**
     * Constrói a estrutura do JWT (Header + Payload + Signature).
     */
    private String buildToken(Map<String, Object> extraClaims, UserDetails userDetails, long expirationMillis) {
        var roles = userDetails.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());
        
        extraClaims.put("roles", roles);

        return Jwts.builder()
                .setClaims(extraClaims)
                .setSubject(userDetails.getUsername())
                .setIssuedAt(new Date(System.currentTimeMillis()))
                .setExpiration(new Date(System.currentTimeMillis() + expirationMillis))
                .signWith(getSignInKey(), SignatureAlgorithm.HS256)
                .compact();
    }

    /**
     * Valida se o token pertence ao usuário que está tentando se autenticar
     * e se o token ainda não expirou.
     * * @param userDetails Os dados do usuário carregados do banco de dados.
     */
    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername())) && !isTokenExpired(token);
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    /**
     * Faz o "parse" do token.
     * Esse método lança exceção se o token tiver sido alterado (assinatura inválida)
     * ou se estiver expirado.
     */
    private Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSignInKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * Decodifica a chave secreta que está em Base64 no application.yml
     * e transforma em um objeto Key criptográfico HMAC-SHA.
     */
    private Key getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}