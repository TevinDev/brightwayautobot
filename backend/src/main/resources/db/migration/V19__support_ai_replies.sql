-- Replies written by the AI support assistant have no author account.
ALTER TABLE support_messages ALTER COLUMN author_id DROP NOT NULL;
ALTER TABLE support_messages ADD COLUMN ai BOOLEAN NOT NULL DEFAULT FALSE;
