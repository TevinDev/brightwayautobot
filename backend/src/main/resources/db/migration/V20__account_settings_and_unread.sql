-- Account settings: change of email (confirmed from the new address) and optional two-step sign-in for customers.
ALTER TABLE users ADD COLUMN pending_email VARCHAR(255);
ALTER TABLE users ADD COLUMN totp_pending TEXT;

ALTER TABLE email_tokens DROP CONSTRAINT ck_email_tokens_purpose;
ALTER TABLE email_tokens ADD CONSTRAINT ck_email_tokens_purpose
    CHECK (purpose IN ('EMAIL_VERIFICATION', 'PASSWORD_RESET', 'EMAIL_CHANGE'));

-- When the customer last opened a support request, so the menu can show unread replies.
ALTER TABLE support_requests ADD COLUMN customer_seen_at TIMESTAMPTZ;
