package com.project.online_platform.account.repository;

import com.project.online_platform.account.entity.RefreshToken;
import com.project.online_platform.account.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    // Tìm refresh token theo chuỗi token gửi lên
    Optional<RefreshToken> findByToken(String token);

    // Xóa tất cả refresh token của một user (dùng khi Đăng xuất)
    int deleteByUser(User user);
}
