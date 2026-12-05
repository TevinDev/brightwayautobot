-- V22: Business email is on hold. HostAfrica does not offer HMailPlus to resellers, so the Email page is
-- hidden until a provider is chosen. Staff can turn it back on in Admin > Settings.
INSERT INTO feature_flags (flag_key, enabled, description) VALUES
('business_email', FALSE, 'Show the Email page (business email setup for customer domains). On hold: no email provider yet')
ON CONFLICT (flag_key) DO NOTHING;
