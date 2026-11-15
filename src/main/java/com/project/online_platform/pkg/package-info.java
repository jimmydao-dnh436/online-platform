/**
 * Infrastructure shared by every business module (JWT utilities, error model).
 * Declared OPEN so other modules may use its sub-packages without Spring Modulith reporting a violation.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.project.online_platform.pkg;

import org.springframework.modulith.ApplicationModule;