-- V18: clear course thumbnail URLs that the application would refuse today.
--
-- Why: thumbnails are rendered by other users' browsers (catalog, My Courses, admin list). The API validates new
-- values with shared.web.HttpUrls (absolute http/https URL with a host, no user info, valid port, at most 500
-- characters), but rows written before that rule existed may hold javascript:/data:/file: URLs, relative paths,
-- "trusted-site@evil-site" user-info links or over-long strings. NULL is the safe value: the clients already show a
-- placeholder for a course without a thumbnail, and the owner can set a new URL, which is validated.
--
-- Only the columns that fail the rule are touched, and only thumbnail_url: version, updated_at and status stay as
-- they are, so no editor form is invalidated by this clean-up. Running the statement again updates zero rows.
-- The accepted shape mirrors HttpUrls: scheme http/https (any case), then an authority of at least one character
-- without '/', '?', '#', '@' or whitespace, then an optional path/query/fragment without whitespace.
-- The column is VARCHAR(500), so the length test is a guard that never fires on this schema.
-- The port check refuses a numeric port above 65535 in the authority.

UPDATE courses
SET thumbnail_url = NULL
WHERE thumbnail_url IS NOT NULL
  AND (
        char_length(thumbnail_url) > 500
        OR thumbnail_url !~* '^https?://[^/?#@[:space:]]+([/?#][^[:space:]]*)?$'
        OR thumbnail_url ~* '^https?://[^/?#]*:(6553[6-9]|655[4-9][0-9]|65[6-9][0-9]{2}|6[6-9][0-9]{3}|[7-9][0-9]{4}|[0-9]{6,})([/?#]|$)'
      );
