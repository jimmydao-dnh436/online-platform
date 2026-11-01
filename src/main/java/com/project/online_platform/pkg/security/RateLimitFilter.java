package com.project.online_platform.pkg.security;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private final Map<String, Bucket> cache = new ConcurrentHashMap<>();

    private Bucket createNewBucket() {
        // Tối đa 5 token, mỗi 1 phút nạp đầy 5 token
        Refill refill = Refill.intervally(5, Duration.ofMinutes(1));
        Bandwidth limit = Bandwidth.classic(5, refill);
        return Bucket.builder()
                .addLimit(limit)
                .build();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        // Chỉ chặn với POST /api/v1/auth/login
        if (request.getRequestURI().endsWith("/api/v1/auth/login")
                && "POST".equalsIgnoreCase(request.getMethod())) {

            String clientIp = request.getRemoteAddr();
            Bucket bucket = cache.computeIfAbsent(clientIp, k -> createNewBucket());

            if (bucket.tryConsume(1)) {
                System.out.println(">>> [RateLimit] IP " + clientIp + " gọi login. Token còn lại: " + bucket.getAvailableTokens());
                filterChain.doFilter(request, response);
            } else {
                System.out.println(">>> [RateLimit] IP " + clientIp + " ĐÃ BỊ CHẶN (Hết token)!");
                response.setStatus(429);
                response.setContentType("application/json;charset=UTF-8");
                response.getWriter().write("{\"error\": \"RATE_LIMIT_EXCEEDED\", \"message\": \"Bạn đã thử đăng nhập quá 5 lần/phút. Vui lòng thử lại sau!\"}");
            }
        } else {
            filterChain.doFilter(request, response);
        }
    }
}