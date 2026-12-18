-- V6: Flag timestamp for licences expiring within 30 days

ALTER TABLE licences
    ADD COLUMN expiring_soon_flagged_at TIMESTAMPTZ;
