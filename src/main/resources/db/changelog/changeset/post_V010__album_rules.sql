UPDATE album SET visibility = 'ALL_USERS' WHERE visibility IS NULL;
ALTER TABLE album ALTER COLUMN visibility SET NOT NULL;

-- A post is in an album once. Also makes finding the posts of an album fast.
CREATE UNIQUE INDEX post_album_album_post_idx ON post_album (album_id, post_id);
CREATE INDEX post_album_post_idx ON post_album (post_id);
