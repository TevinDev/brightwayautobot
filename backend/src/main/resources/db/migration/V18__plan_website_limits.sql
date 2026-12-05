-- How many websites an account may have, by the best paid plan it holds.
UPDATE subscription_plans SET features = features || '{"max_websites": 1}'::jsonb WHERE code = 'STARTER';
UPDATE subscription_plans SET features = features || '{"max_websites": 3}'::jsonb WHERE code = 'BUSINESS';
UPDATE subscription_plans SET features = features || '{"max_websites": 5}'::jsonb WHERE code = 'PROFESSIONAL';
UPDATE subscription_plans SET features = features || '{"max_websites": 10}'::jsonb WHERE code = 'ECOMMERCE';

UPDATE subscription_plans SET highlights = highlights || '["1 website"]'::jsonb WHERE code = 'STARTER';
UPDATE subscription_plans SET highlights = highlights || '["Up to 3 websites on your account"]'::jsonb WHERE code = 'BUSINESS';
UPDATE subscription_plans SET highlights = highlights || '["Up to 5 websites on your account"]'::jsonb WHERE code = 'PROFESSIONAL';
UPDATE subscription_plans SET highlights = highlights || '["Up to 10 websites on your account"]'::jsonb WHERE code = 'ECOMMERCE';
