package com.project.online_platform.user.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Scheduled} for the token cleanup of this module. Declared here as well as in the Interaction module
 * so the cleanup does not silently stop if that module's configuration changes; enabling scheduling twice is harmless.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class UserSchedulingConfig {
}
