-- One-off clean-up for a database filled before the sample data lost its "[Demo]" labels. A new database does not
-- need it. It renames the sample categories, courses and accounts in place, so enrolments, progress and comments
-- stay. Running it twice changes nothing. Run it before index.mjs, which finds its records by title:
--   docker compose exec -T db sh -c 'psql -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" "$POSTGRES_DB"' < scripts/seed-demo/remove-demo-labels.sql
BEGIN;

-- The slug follows the title unless another row already uses it; then the old address simply stays valid.
UPDATE categories c
SET title = substr(c.title, 8),
    slug  = CASE WHEN c.slug LIKE 'demo-%' AND NOT EXISTS (SELECT 1 FROM categories o WHERE o.slug = substr(c.slug, 6))
                 THEN substr(c.slug, 6) ELSE c.slug END
WHERE c.title LIKE '[Demo] %';

-- The version changes too, so an edit form opened before this script reports a conflict instead of undoing it.
UPDATE courses c
SET title   = substr(c.title, 8),
    slug    = CASE WHEN c.slug LIKE 'demo-%' AND NOT EXISTS (SELECT 1 FROM courses o WHERE o.slug = substr(c.slug, 6))
                   THEN substr(c.slug, 6) ELSE c.slug END,
    version = c.version + 1
WHERE c.title LIKE '[Demo] %';

UPDATE notifications
SET title = replace(title, '[Demo] ', ''), message = replace(message, '[Demo] ', '')
WHERE title LIKE '%[Demo] %' OR message LIKE '%[Demo] %';

-- Same names as data.mjs. The old display name is part of the condition, so a renamed account is left alone.
UPDATE users u
SET display_name = n.new_name
FROM (VALUES
    ('demo_instructor1', 'Demo Instructor One', 'Minh Tran'),
    ('demo_instructor2', 'Demo Instructor Two', 'Laura Bennett'),
    ('demo_instructor3', 'Demo Instructor Three', 'Daniel Okafor'),
    ('demo_learner1', 'Demo Learner One', 'An Le'),
    ('demo_learner2', 'Demo Learner Two', 'Sofia Martins'),
    ('demo_learner3', 'Demo Learner Three', 'Khoa Pham'),
    ('demo_learner4', 'Demo Learner Four', 'Emily Carter'),
    ('demo_learner5', 'Demo Learner Five', 'Huy Vo'),
    ('demo_learner6', 'Demo Learner Six', 'Priya Nair'),
    ('demo_learner7', 'Demo Learner Seven', 'Linh Dang'),
    ('demo_learner8', 'Demo Learner Eight', 'Marco Rossi'),
    ('demo_learner9', 'Demo Learner Nine', 'Yuki Tanaka'),
    ('demo_learner10', 'Demo Learner Ten', 'Thao Bui'),
    ('demo_learner11', 'Demo Learner Eleven', 'Noah Fischer'),
    ('demo_learner12', 'Demo Learner Twelve', 'Mai Hoang'),
    ('demo_learner13', 'Demo Learner Thirteen', 'Lucas Silva'),
    ('demo_learner14', 'Demo Learner Fourteen', 'Quang Do'),
    ('demo_learner15', 'Demo Learner Fifteen', 'Hannah Kim'),
    ('demo_spammer', 'Demo Spam Account', 'Quick Profit Club')
) AS n (username, old_name, new_name)
WHERE u.username = n.username AND u.display_name = n.old_name;

COMMIT;
