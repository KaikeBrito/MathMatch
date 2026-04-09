-- Idempotent bootstrap patch for legacy dev databases.
-- Keeps local schemas compatible with current TutorProfile/ShedLock mappings.

ALTER TABLE tutor_profiles
    ADD COLUMN IF NOT EXISTS verification_status VARCHAR(30);

UPDATE tutor_profiles
SET verification_status = CASE
    WHEN verified = TRUE THEN 'APPROVED'
    ELSE 'PENDING_DOCUMENTS'
END
WHERE verification_status IS NULL;

ALTER TABLE tutor_profiles
    ALTER COLUMN verification_status SET DEFAULT 'PENDING_DOCUMENTS';

UPDATE tutor_profiles
SET verification_status = 'PENDING_DOCUMENTS'
WHERE verification_status IS NULL;

ALTER TABLE tutor_profiles
    ALTER COLUMN verification_status SET NOT NULL;

CREATE TABLE IF NOT EXISTS shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP    NOT NULL,
    locked_at  TIMESTAMP    NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
