-- Plan wording now matches what is built. The contact form and the search engine basics (page title and
-- description, sitemap, link previews) are in every plan, so they are listed on Starter. The Professional
-- "Search engine settings (coming soon)" line is removed because it promised something that does not exist yet:
-- customer-editable search settings. The seo_settings flag stays off and is reserved for that.
UPDATE subscription_plans SET highlights =
    '["A simple website", "A free Brightway domain", "3 professional designs", "Your logo and colours", "A contact form that sends messages to you", "Set up so Google can find you", "AI help to write your website (3 drafts a month)"]'::jsonb
 WHERE code = 'STARTER';

UPDATE subscription_plans SET highlights =
    '["Everything in Business", "9 designs, including Premium", "See how many people visit", "AI help to write your website (30 drafts a month)"]'::jsonb
 WHERE code = 'PROFESSIONAL';

UPDATE feature_flags
   SET description = 'Customer-editable search engine settings. Not built yet: leave off. Basic search setup is on for every website.'
 WHERE flag_key = 'seo_settings';
