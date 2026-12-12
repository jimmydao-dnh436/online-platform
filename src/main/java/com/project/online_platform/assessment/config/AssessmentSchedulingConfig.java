package com.project.online_platform.assessment.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables {@code @Scheduled} for the attempt expiry job of this module. Declared here as well as in the other modules
 * so the job does not silently stop if one of them changes; enabling scheduling several times is harmless.
 */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class AssessmentSchedulingConfig {
}
