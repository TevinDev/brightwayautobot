-- V11: Professional website looks.
--   * Two new section types: customer reviews (TESTIMONIALS) and questions and answers (FAQ).
--   * A second layout version for the six existing looks, so new and switched websites get the fuller,
--     conventional structure (hero, services, about, reviews, questions, contact). Websites already built
--     keep the version they were created with.
--   * Three new Premium looks (Professional plan and above).

ALTER TABLE page_sections DROP CONSTRAINT ck_page_sections_type;
ALTER TABLE page_sections ADD CONSTRAINT ck_page_sections_type CHECK (section_type IN
    ('HERO', 'ABOUT', 'SERVICES', 'GALLERY', 'HOURS', 'LOCATION', 'CONTACT', 'WHATSAPP_CTA', 'TESTIMONIALS', 'FAQ'));

INSERT INTO templates (id, code, name, categories, tier) VALUES
('20000000-0000-0000-0000-000000000007', 'studio-showcase', 'Studio showcase',
 'FREELANCER,CONSULTING,STARTUP,PROFESSIONAL,OTHER', 'PREMIUM'),
('20000000-0000-0000-0000-000000000008', 'boutique-luxe', 'Boutique luxe',
 'CLOTHING,RETAIL,SALON,BEAUTY,RESTAURANT,FOOD', 'PREMIUM'),
('20000000-0000-0000-0000-000000000009', 'impact-agency', 'Impact agency',
 'STARTUP,CONSULTING,CONSTRUCTION,ELECTRICAL,PLUMBING,OTHER', 'PREMIUM');

-- Layout version 2 for the six existing looks.
INSERT INTO template_versions (id, template_id, version, layout)
SELECT gen_random_uuid(), t.id, 2, v.layout::jsonb
FROM templates t
JOIN (VALUES
  ('service-business',
   '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"ABOUT","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"HOURS","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
  ('salon-beauty',
   '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"ABOUT","visible":true},{"type":"GALLERY","visible":true},{"type":"HOURS","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
  ('restaurant',
   '[{"type":"HERO","visible":true},{"type":"ABOUT","visible":true},{"type":"SERVICES","visible":true},{"type":"GALLERY","visible":true},{"type":"HOURS","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
  ('retail-clothing',
   '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"GALLERY","visible":true},{"type":"ABOUT","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"CONTACT","visible":true}]'),
  ('professional-services',
   '[{"type":"HERO","visible":true},{"type":"ABOUT","visible":true},{"type":"SERVICES","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"CONTACT","visible":true}]'),
  ('startup-corporate',
   '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"ABOUT","visible":true},{"type":"GALLERY","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"CONTACT","visible":true}]')
) AS v(code, layout) ON v.code = t.code;

-- Layout version 1 for the three new Premium looks.
INSERT INTO template_versions (id, template_id, version, layout)
SELECT gen_random_uuid(), t.id, 1, v.layout::jsonb
FROM templates t
JOIN (VALUES
  ('studio-showcase',
   '[{"type":"HERO","visible":true},{"type":"GALLERY","visible":true},{"type":"SERVICES","visible":true},{"type":"ABOUT","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
  ('boutique-luxe',
   '[{"type":"HERO","visible":true},{"type":"ABOUT","visible":true},{"type":"GALLERY","visible":true},{"type":"SERVICES","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"HOURS","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
  ('impact-agency',
   '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"ABOUT","visible":true},{"type":"GALLERY","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"CONTACT","visible":true}]')
) AS v(code, layout) ON v.code = t.code;
