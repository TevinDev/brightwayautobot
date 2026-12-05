-- V9: A purchased domain is paid for BEFORE it is registered with the registrar.
-- New states: AWAITING_PAYMENT (reserved while the customer pays) and REGISTERING (paid, registrar call
-- pending or being retried). The registry needs full contact details, so those are stored too.
ALTER TABLE domains DROP CONSTRAINT ck_domains_status;
ALTER TABLE domains ADD CONSTRAINT ck_domains_status
    CHECK (status IN ('AWAITING_PAYMENT', 'REGISTERING', 'PENDING_VERIFICATION', 'ACTIVE', 'FAILED', 'REMOVED'));

ALTER TABLE domains ADD COLUMN registrant_phone       VARCHAR(30);
ALTER TABLE domains ADD COLUMN registrant_address     VARCHAR(255);
ALTER TABLE domains ADD COLUMN registrant_city        VARCHAR(100);
ALTER TABLE domains ADD COLUMN registrant_province    VARCHAR(100);
ALTER TABLE domains ADD COLUMN registrant_postal_code VARCHAR(20);
ALTER TABLE domains ADD COLUMN registrant_country     VARCHAR(2);
-- What the customer is charged for the first year (retail, VAT included), fixed when they start buying.
ALTER TABLE domains ADD COLUMN price_cents            BIGINT;
-- Registrar attempts after payment. Used to stop retrying forever and flag the domain for staff.
ALTER TABLE domains ADD COLUMN register_attempts      INT NOT NULL DEFAULT 0;

CREATE INDEX ix_domains_registering ON domains (status, last_checked_at) WHERE status = 'REGISTERING';
