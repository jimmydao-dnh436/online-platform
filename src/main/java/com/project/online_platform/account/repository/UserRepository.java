package com.project.online_platform.account.repository;

import com.project.online_platform.account.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    // Tìm người dùng theo email (dùng cho hàm Đăng nhập)
    Optional<User> findByEmail(String email);

    // Kiểm tra email đã được đăng ký chưa (dùng cho hàm Đăng ký)
    Boolean existsByEmail(String email);
}