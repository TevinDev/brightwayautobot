-- V10: Website looks are limited by plan, and plans carry an AI drafting allowance.
--
--   ESSENTIAL looks: every plan.   PLUS looks: Business and above.   PREMIUM looks: Professional and above.
--
-- The numbers below are the defaults. They live in the plan's `features` column, so they can be changed
-- without a code release. AI drafts per month are sized so the worst-case AI cost stays around 2% of the
-- plan price (budgeting R0.15 per draft): 3 -> R0.45, 15 -> R2.25, 30 -> R4.50, 50 -> R7.50.

ALTER TABLE templates ADD COLUMN tier VARCHAR(12) NOT NULL DEFAULT 'ESSENTIAL';
ALTER TABLE templates ADD CONSTRAINT ck_templates_tier CHECK (tier IN ('ESSENTIAL', 'PLUS', 'PREMIUM'));

UPDATE templates SET tier = 'PLUS'
 WHERE code IN ('retail-clothing', 'professional-services', 'startup-corporate');

UPDATE subscription_plans SET features = features ||
    '{"designs_plus": false, "designs_premium": false, "all_palettes": false, "ai_site_drafts_per_month": 3}'::jsonb
 WHERE code = 'STARTER';
UPDATE subscription_plans SET features = features ||
    '{"designs_plus": true, "designs_premium": false, "all_palettes": true, "ai_site_drafts_per_month": 15}'::jsonb
 WHERE code = 'BUSINESS';
UPDATE subscription_plans SET features = features ||
    '{"designs_plus": true, "designs_premium": true, "all_palettes": true, "ai_site_drafts_per_month": 30}'::jsonb
 WHERE code = 'PROFESSIONAL';
UPDATE subscription_plans SET features = features ||
    '{"designs_plus": true, "designs_premium": true, "all_palettes": true, "ai_site_drafts_per_month": 50}'::jsonb
 WHERE code = 'ECOMMERCE';

UPDATE subscription_plans SET highlights =
    '["A simple website", "A free Brightway domain", "3 professional designs", "Your logo and colours", "AI help to write your website (3 drafts a month)"]'::jsonb
 WHERE code = 'STARTER';
UPDATE subscription_plans SET highlights =
    '["Everything in Starter", "Use your own domain", "WhatsApp buttons on your website", "6 designs and every colour scheme", "Picture gallery and more sections", "AI help to write your website (15 drafts a month)"]'::jsonb
 WHERE code = 'BUSINESS';
UPDATE subscription_plans SET highlights =
    '["Everything in Business", "9 designs, including Premium", "See how many people visit", "Search engine settings (coming soon)", "AI help to write your website (30 drafts a month)"]'::jsonb
 WHERE code = 'PROFESSIONAL';
UPDATE subscription_plans SET highlights =
    '["Everything in Professional", "Your own online shop", "Customers pay straight into your bank account", "Order management", "AI help to write your website (50 drafts a month)"]'::jsonb
 WHERE code = 'ECOMMERCE';
