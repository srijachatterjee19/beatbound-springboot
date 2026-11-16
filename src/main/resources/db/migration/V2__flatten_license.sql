-- Keep only the license type, as a single "license" column on songs.
-- Existing rows keep their value: license_type is renamed, not re-created.

ALTER TABLE songs RENAME COLUMN license_type TO license;

ALTER TABLE songs DROP COLUMN license_credit_required;
ALTER TABLE songs DROP COLUMN license_commercial_use;
ALTER TABLE songs DROP COLUMN license_platform_notes;
ALTER TABLE songs DROP COLUMN license_attribution;
