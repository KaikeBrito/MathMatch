-- V15: Robustness improvements

-- Partial unique index: prevents multiple active (non-FAILED) payments per booking
CREATE UNIQUE INDEX IF NOT EXISTS idx_one_active_payment_per_booking
ON payments(booking_id)
WHERE status <> 'FAILED';

-- Add optimistic locking column to payments table
ALTER TABLE payments ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- ShedLock table for distributed job locking
CREATE TABLE IF NOT EXISTS shedlock (
    name       VARCHAR(64)  NOT NULL,
    lock_until TIMESTAMP    NOT NULL,
    locked_at  TIMESTAMP    NOT NULL,
    locked_by  VARCHAR(255) NOT NULL,
    PRIMARY KEY (name)
);
