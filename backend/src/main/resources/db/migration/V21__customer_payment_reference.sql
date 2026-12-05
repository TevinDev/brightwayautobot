-- V21: every customer account has one permanent bank transfer reference (for example BW-K7M2QX9P).
-- The customer uses it for every EFT, and staff use it to find the account when money arrives.
CREATE TABLE customer_payment_references (
    owner_user_id UUID PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    reference     VARCHAR(20) NOT NULL UNIQUE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Each payment remembers the customer reference it was shown with, so the admin list can be searched by it.
ALTER TABLE payments ADD COLUMN customer_reference VARCHAR(20);
CREATE INDEX ix_payments_customer_reference ON payments (customer_reference) WHERE customer_reference IS NOT NULL;

-- Existing EFT customers keep the reference of their most recent bank transfer, so nothing they already
-- saved in their banking app stops working.
INSERT INTO customer_payment_references (owner_user_id, reference)
SELECT DISTINCT ON (b.owner_user_id) b.owner_user_id, p.provider_ref
FROM payments p JOIN businesses b ON b.id = p.business_id
WHERE p.method = 'MANUAL_EFT' AND p.provider_ref IS NOT NULL
ORDER BY b.owner_user_id, p.created_at DESC
ON CONFLICT DO NOTHING;

UPDATE payments p SET customer_reference = r.reference
FROM businesses b JOIN customer_payment_references r ON r.owner_user_id = b.owner_user_id
WHERE b.id = p.business_id AND p.method = 'MANUAL_EFT';
