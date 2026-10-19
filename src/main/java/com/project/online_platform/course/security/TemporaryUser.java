package com.project.online_platform.course.security;

import org.springframework.stereotype.Component;

@Component
public class TemporaryUser implements CurrentUserProvider {

    // Giả lập có 1 instructor 
    // Có modole J&T Authentication -> gọi role 
    private static final Long TEMP_INSTRUCTOR_ID = 1L;

    @Override
    public Long currentUserId() {
        return TEMP_INSTRUCTOR_ID;
    }

} 