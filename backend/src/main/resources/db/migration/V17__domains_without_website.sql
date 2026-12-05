-- V17: a customer can own a domain (and use it for email) without having a website.
-- website_id is now optional, and deleting a website no longer deletes the customer's domain.
ALTER TABLE domains ALTER COLUMN website_id DROP NOT NULL;
ALTER TABLE domains DROP CONSTRAINT domains_website_id_fkey;
ALTER TABLE domains ADD CONSTRAINT domains_website_id_fkey
    FOREIGN KEY (website_id) REFERENCES websites (id) ON DELETE SET NULL;
