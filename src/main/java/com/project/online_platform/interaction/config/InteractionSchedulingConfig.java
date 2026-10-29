package com.project.online_platform.interaction.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Enables the periodic deadline-reminder scan (FR-INT-09). */
@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class InteractionSchedulingConfig {
}
