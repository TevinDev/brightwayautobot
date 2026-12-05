-- V8: 7-day free trial. No payment details are collected. A trial is a subscription row with status TRIAL.
-- trial_ends_at stays on the row after the customer pays, so "has this business had a trial?" is
-- answered by the row itself and a business can only ever have one.
ALTER TABLE subscriptions ADD COLUMN trial_ends_at TIMESTAMPTZ;

ALTER TABLE subscriptions DROP CONSTRAINT ck_subscriptions_status;
ALTER TABLE subscriptions ADD CONSTRAINT ck_subscriptions_status
    CHECK (status IN ('TRIAL', 'ACTIVE', 'PAST_DUE', 'EXPIRED'));

-- At most one live subscription (trial included) per business.
DROP INDEX uq_subscriptions_live;
CREATE UNIQUE INDEX uq_subscriptions_live ON subscriptions (business_id)
    WHERE status IN ('TRIAL', 'ACTIVE', 'PAST_DUE');

-- At most one trial per business, ever.
CREATE UNIQUE INDEX uq_subscriptions_one_trial ON subscriptions (business_id)
    WHERE trial_ends_at IS NOT NULL;

UPDATE faq_items
SET answer = 'Start with a free 7-day trial. No card needed. After that, plans start at R99 per month and prices include VAT. You can change or cancel your plan any time. Cancelling takes effect at the end of the month you have paid for.'
WHERE id = '50000000-0000-0000-0000-000000000004';

UPDATE faq_items
SET answer = 'Your website stays online for 7 days while you sort it out. After that it is paused. Nothing is deleted, and it comes back as soon as you pay. If your free trial ends and you have not subscribed, your website is paused straight away until you do.'
WHERE id = '50000000-0000-0000-0000-000000000007';
