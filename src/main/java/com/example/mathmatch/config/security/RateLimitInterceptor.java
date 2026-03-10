package com.example.mathmatch.config.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Duration;

@Component
@RequiredArgsConstructor
@Slf4j
public class RateLimitInterceptor implements HandlerInterceptor {

    private final StringRedisTemplate redisTemplate;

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
                response.setContentType("application/json");
                response.getWriter().write("{\"error\": \"Muitas requisições. Por favor, aguarde e tente novamente mais tarde.\"}");
                return false;
            }
        }
        return true; 
    }

    private String getClientIP(HttpServletRequest request) {
        String xfHeader = request.getHeader("X-Forwarded-For");
        if (xfHeader == null || xfHeader.isEmpty() || !xfHeader.contains(request.getRemoteAddr())) {
            return request.getRemoteAddr();
        }
        return xfHeader.split(",")[0];
    }
}