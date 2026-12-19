-- Real sign-in: a BCrypt hash per user. Seeded demo users get theirs at startup (procure.auth.demo-password).
ALTER TABLE app_user ADD COLUMN password_hash VARCHAR(100) NULL;
