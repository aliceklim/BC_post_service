-- updated_at also changes when a comment is moderated, so it can't tell whether the author changed the text
ALTER TABLE comment ADD COLUMN edited_at TIMESTAMPTZ;
