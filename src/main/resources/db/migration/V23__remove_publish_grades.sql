-- Remove the "publish grades" feature (owner decision 21/12/2026): a GRADED attempt shows its score as soon as it is
-- submitted, so the permission assessment:grades:publish and the grades_published flag are no longer used.
--
-- Permission: the application enum (Permission) no longer has ASSESSMENT_GRADES_PUBLISH, and RolePermissionRegistry
-- refuses to start when the enum and the tables differ, so the rows go in the same release. role_permissions
-- references permissions (fk_role_permissions_permission), so its rows are deleted first. V8 is already released and
-- is left untouched.
DELETE FROM role_permissions WHERE permission_code = 'assessment:grades:publish';
DELETE FROM permissions WHERE code = 'assessment:grades:publish';

-- Column: assessments.grades_published is deliberately NOT dropped now (expand/contract). The entity no longer maps it
-- and the column keeps its V6 default (NOT NULL DEFAULT FALSE), so inserts that omit it still work. Drop it in a
-- later migration. Only the column is backward compatible: a rollback to the previous release would also need the
-- two deleted rows re-inserted by hand, because that release still has the enum constant and RolePermissionRegistry
-- refuses to start when the enum and the tables differ.
COMMENT ON COLUMN assessments.grades_published IS 'Deprecated: unused since V23';
