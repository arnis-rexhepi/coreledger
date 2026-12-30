-- Demo users are shared by every visitor of a public demo, so they may not change their own
-- password, name or sign-in settings, and they only see their own session.
ALTER TABLE users ADD COLUMN demo boolean NOT NULL DEFAULT false;
