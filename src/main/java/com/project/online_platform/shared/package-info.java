/**
 * Shared kernel: cross-cutting code any module may use - the error type and its HTTP advices, HTTP
 * security and JWT, the caller's identity, application-wide configuration, paging, the audit event
 * and the small contracts between modules that would otherwise depend on each other in a cycle.
 * <p>
 * Declared OPEN so every module can depend on it. It must never depend on another module.
 */
@org.springframework.modulith.ApplicationModule(type = org.springframework.modulith.ApplicationModule.Type.OPEN)
package com.project.online_platform.shared;
