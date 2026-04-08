package com.example.mathmatch.config.security;

import com.example.mathmatch.shared.exception.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimitInterceptor implements HandlerInterceptor {

    private final StringRedisTemplate redisTemplate;
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        
        if (handler instanceof HandlerMethod handlerMethod) {
            RateLimit rateLimit = handlerMethod.getMethodAnnotation(RateLimit.class);
            
            if (rateLimit == null) {
                return true;
            }

            String clientIp = getClientIP(request);
            String endpoint = request.getRequestURI();
            
            String redisKey = "rate_limit:" + clientIp + ":" + endpoint;

            Long requestCount = redisTemplate.opsForValue().increment(redisKey);

            if (requestCount != null && requestCount == 1) {
                redisTemplate.expire(redisKey, Duration.ofSeconds(rateLimit.windowInSeconds()));
            }

            if (requestCount != null && requestCount > rateLimit.requests()) {
                log.warn("🚨 [RATE LIMIT] IP {} bloqueado no endpoint {}. Limite: {} req/{}s", 
                        clientIp, endpoint, rateLimit.requests(), rateLimit.windowInSeconds());
                
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                ErrorResponse error = new ErrorResponse(
                        LocalDateTime.now(), 429, "Too Many Requests",
                        "Muitas requisições. Por favor, aguarde e tente novamente mais tarde.",
                        request.getRequestURI());
                response.getWriter().write(MAPPER.writeValueAsString(error));
                return false;
            }
        }
        return true; 
    }

    private String getClientIP(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}