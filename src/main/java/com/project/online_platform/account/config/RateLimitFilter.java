package com.project.online_platform.account.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class RateLimitFilter implements Filter {

    // Lưu trữ xô (Bucket) tương ứng cho từng IP
    private final Map<String, Bucket> cache = new ConcurrentHashMap<>();

    // Quy tắc: Tạo xô chứa tối đa 5 token, mỗi 1 phút nạp lại 5 token
    private Bucket createNewBucket() {
        Refill refill = Refill.intervally(5, Duration.ofMinutes(1));
        Bandwidth limit = Bandwidth.classic(5, refill);
        return Bucket.builder()
                .addLimit(limit)
                .build();
    }


    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        // Chỉ áp dụng Rate Limit cho đường dẫn API Đăng nhập
        if (httpRequest.getRequestURI().endsWith("/api/v1/auth/login")) {
            String clientIp = httpRequest.getRemoteAddr();
            Bucket bucket = cache.computeIfAbsent(clientIp, k -> createNewBucket());

            // Thử lấy 1 token (1 lượt bấm/gửi request)
            if (bucket.tryConsume(1)) {
                chain.doFilter(request, response); // Cho phép đi tiếp
            }
            else {
                // Vượt quá 5 lần/phút -> Trả về lỗi HTTP 429 Too Many Requests
                httpResponse.setStatus(429);
                httpResponse.setContentType("text/plain;charset=UTF-8");
                httpResponse.getWriter().write("Bạn đã thử đăng nhập quá 5 lần/phút. Vui lòng thử lại sau!");
            }
        } else {
            chain.doFilter(request, response); // Các API khác cho qua bình thường
        }
    }
}