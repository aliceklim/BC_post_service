ALTER TABLE likes ADD COLUMN album_id BIGINT;
ALTER TABLE likes ADD CONSTRAINT fk_likes_album_id FOREIGN KEY (album_id) REFERENCES album (id) ON DELETE CASCADE;
CREATE UNIQUE INDEX likes_album_user_idx ON likes (album_id, user_id) WHERE album_id IS NOT NULL;
