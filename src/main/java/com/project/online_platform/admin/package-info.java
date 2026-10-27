/**
 * Administration module (SRS 5.6, group ADM). Owners: Nhân, Phúc. API: docs/api/admin-api.md.
 * <p>
 * Every endpoint requires the platform role ADMIN. The module never writes other modules' tables: it acts
 * through {@code CourseApi}, {@code LearningApi} and the shared contracts {@code AccountAdministration} and
 * {@code ContentModeration}, and records each action in the audit log.
 */
package com.project.online_platform.admin;
