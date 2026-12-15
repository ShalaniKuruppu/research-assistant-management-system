ALTER TABLE users
    ADD COLUMN IF NOT EXISTS registration_status VARCHAR(20) NOT NULL DEFAULT 'APPROVED';

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1
        FROM pg_constraint
        WHERE conname = 'users_registration_status_valid'
    ) THEN
        ALTER TABLE users
            ADD CONSTRAINT users_registration_status_valid
            CHECK (registration_status IN ('PENDING', 'APPROVED', 'REJECTED'));
    END IF;
END $$;
