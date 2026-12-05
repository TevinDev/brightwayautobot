-- V14: Modern website sections.
--   * Three new section types: figures (STATS), numbered steps (PROCESS) and reasons to choose the
--     business (WHY_US). New websites that use them start with example text that stays hidden on the
--     live website until the owner replaces it. Figures are never filled in for the owner.
--   * A newer layout version for the five looks that suit them. Websites already built keep the version
--     they were created with, and get the new sections only if their owner switches look.

ALTER TABLE page_sections DROP CONSTRAINT ck_page_sections_type;
ALTER TABLE page_sections ADD CONSTRAINT ck_page_sections_type CHECK (section_type IN
    ('HERO', 'ABOUT', 'SERVICES', 'GALLERY', 'HOURS', 'LOCATION', 'CONTACT', 'WHATSAPP_CTA', 'TESTIMONIALS', 'FAQ',
     'STATS', 'PROCESS', 'WHY_US'));

INSERT INTO template_versions (id, template_id, version, layout)
SELECT gen_random_uuid(), t.id, v.version, v.layout::jsonb
FROM templates t
JOIN (VALUES
  ('service-business', 3,
   '[{"type":"HERO","visible":true},{"type":"STATS","visible":true},{"type":"SERVICES","visible":true},{"type":"WHY_US","visible":true},{"type":"PROCESS","visible":true},{"type":"ABOUT","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"HOURS","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
  ('retail-clothing', 3,
   '[{"type":"HERO","visible":true},{"type":"SERVICES","visible":true},{"type":"GALLERY","visible":true},{"type":"ABOUT","visible":true},{"type":"WHY_US","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"CONTACT","visible":true}]'),
  ('professional-services', 3,
   '[{"type":"HERO","visible":true},{"type":"STATS","visible":true},{"type":"ABOUT","visible":true},{"type":"SERVICES","visible":true},{"type":"PROCESS","visible":true},{"type":"WHY_US","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"CONTACT","visible":true}]'),
  ('startup-corporate', 3,
   '[{"type":"HERO","visible":true},{"type":"STATS","visible":true},{"type":"SERVICES","visible":true},{"type":"PROCESS","visible":true},{"type":"ABOUT","visible":true},{"type":"WHY_US","visible":true},{"type":"GALLERY","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"CONTACT","visible":true}]'),
  ('studio-showcase', 2,
   '[{"type":"HERO","visible":true},{"type":"STATS","visible":true},{"type":"GALLERY","visible":true},{"type":"SERVICES","visible":true},{"type":"PROCESS","visible":true},{"type":"ABOUT","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"WHATSAPP_CTA","visible":true},{"type":"LOCATION","visible":true},{"type":"CONTACT","visible":true}]'),
  ('impact-agency', 2,
   '[{"type":"HERO","visible":true},{"type":"STATS","visible":true},{"type":"SERVICES","visible":true},{"type":"PROCESS","visible":true},{"type":"WHY_US","visible":true},{"type":"ABOUT","visible":true},{"type":"GALLERY","visible":true},{"type":"TESTIMONIALS","visible":true},{"type":"FAQ","visible":true},{"type":"CONTACT","visible":true}]')
) AS v(code, version, layout) ON v.code = t.code;
