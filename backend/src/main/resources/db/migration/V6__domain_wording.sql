-- Customer-facing wording: call it a "domain" instead of an "address".
UPDATE subscription_plans
   SET highlights = replace(highlights::text, 'A free Brightway website address', 'A free Brightway domain')::jsonb
 WHERE code = 'STARTER';
UPDATE subscription_plans
   SET description = 'Your own domain and WhatsApp',
       highlights = replace(highlights::text, 'Use your own website address', 'Use your own domain')::jsonb
 WHERE code = 'BUSINESS';
UPDATE faq_items SET answer = 'You get a free Brightway domain. Share the link on WhatsApp, Facebook or your business cards. On the Business plan you can use your own domain, like mybusiness.co.za.'
 WHERE id = '50000000-0000-0000-0000-000000000003';
UPDATE faq_items SET question = 'I already own my domain. Can I use it?',
       answer = 'Yes, on the Business plan or higher. We show you exactly what to add where you bought your domain, and our team will help on WhatsApp if you get stuck.'
 WHERE id = '50000000-0000-0000-0000-000000000006';
UPDATE faq_items SET question = 'Who owns my domain if I buy one through you?'
 WHERE id = '50000000-0000-0000-0000-000000000008';
