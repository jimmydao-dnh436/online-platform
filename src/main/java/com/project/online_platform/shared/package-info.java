/**
 * Shared kernel: cross-cutting types any module may use - the error type, the caller's identity,
 * paging, the audit event and the small contracts between modules that would otherwise depend on
 * each other in a cycle.
 * <p>
 * Declared OPEN so every module can depend on it. It must never depend on another module.
 */
@org.springframework.modulith.ApplicationModule(type = org.springframework.modulith.ApplicationModule.Type.OPEN)
package com.project.online_platform.shared;
