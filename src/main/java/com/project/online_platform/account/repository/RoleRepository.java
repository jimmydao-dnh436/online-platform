package com.project.online_platform.account.repository;

import com.project.online_platform.account.entity.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import java.util.Optional;

@Repository
public interface RoleRepository extends JpaRepository<Role, Integer> {

    // Tìm vai trò theo tên (ví dụ: 'ROLE_STUDENT')
    Optional<Role> findByName(String name);
}