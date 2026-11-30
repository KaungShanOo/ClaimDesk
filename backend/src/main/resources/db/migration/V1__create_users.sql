CREATE TABLE users (
    id            UUID PRIMARY KEY,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('CUSTOMER', 'ADJUSTER')),
    created_at    TIMESTAMPTZ  NOT NULL
);

-- Emails are stored lowercased by the application; the index enforces uniqueness
CREATE UNIQUE INDEX users_email_key ON users (email);
