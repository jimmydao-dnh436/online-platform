package com.project.online_platform.account.service;

import com.project.online_platform.account.dto.*;
import com.project.online_platform.account.entity.RefreshToken;
import com.project.online_platform.account.entity.Role;
import com.project.online_platform.account.entity.User;
import com.project.online_platform.account.repository.RefreshTokenRepository;
import com.project.online_platform.account.repository.RoleRepository;
import com.project.online_platform.account.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;

    // 1. CHỨC NĂNG ĐĂNG KÝ (REGISTER)
    @Transactional
    public String register(RegisterRequest request) {
        // Kiểm tra xem email đã được sử dụng chưa
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new RuntimeException("Lỗi: Email này đã được đăng ký trong hệ thống!");
        }

        // Lấy vai trò mặc định ROLE_STUDENT cho tài khoản mới
        Role studentRole = roleRepository.findByName("ROLE_STUDENT")
                .orElseThrow(() -> new RuntimeException("Lỗi: Không tìm thấy vai trò ROLE_STUDENT"));

        // Tạo đối tượng User và mã hóa mật khẩu băm (BCrypt)
        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .fullName(request.getFullName())
                .status("ACTIVE")
                .roles(Collections.singleton(studentRole))
                .build();

        userRepository.save(user);
        return "Đăng ký tài khoản thành công!";
    }

    // 2. CHỨC NĂNG ĐĂNG NHẬP (LOGIN)
    @Transactional
    public AuthResponse login(LoginRequest request) {
        // Tìm user theo email
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("Lỗi: Email hoặc mật khẩu không chính xác!"));

        // Kiểm tra mật khẩu băm
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new RuntimeException("Lỗi: Email hoặc mật khẩu không chính xác!");
        }

        // Kiểm tra tài khoản có bị khóa không
        if ("BANNED".equals(user.getStatus())) {
            throw new RuntimeException("Tài khoản của bạn đã bị khóa!");
        }

        // Lấy danh sách tên các vai trò của user
        Set<String> roles = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toSet());

        // MÔ PHỎNG TẠO TOKEN (Sau này sẽ nối với JwtUtils để tạo Access Token thật)
        String accessToken = "mock_access_token_" + UUID.randomUUID();

        // Tạo Refresh Token và lưu vào PostgreSQL
        RefreshToken refreshToken = createRefreshToken(user);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken.getToken())
                .tokenType("Bearer")
                .userId(user.getUserId())
                .email(user.getEmail())
                .fullName(user.getFullName())
                .roles(roles)
                .build();
    }

    // 3. TẠO REFRESH TOKEN VÀ LƯU VÀO DATABASE
    public RefreshToken createRefreshToken(User user) {
        // Xóa các refresh token cũ của user này
        refreshTokenRepository.deleteByUser(user);

        // Tạo token mới có hạn dùng 7 ngày
        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .token(UUID.randomUUID().toString())
                .expiryDate(Instant.now().plusSeconds(7 * 24 * 60 * 60)) // 7 ngày
                .isRevoked(false)
                .build();

        return refreshTokenRepository.save(refreshToken);
    }
}