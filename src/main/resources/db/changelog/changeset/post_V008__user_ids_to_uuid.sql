-- user_service identifies users by UUID. Old numeric user ids cannot be mapped to UUIDs,
-- so stop here instead of losing data if any of these tables already contain rows.
DO '
BEGIN
    IF EXISTS (SELECT 1 FROM post WHERE author_id IS NOT NULL)
        OR EXISTS (SELECT 1 FROM comment)
        OR EXISTS (SELECT 1 FROM likes)
        OR EXISTS (SELECT 1 FROM album)
        OR EXISTS (SELECT 1 FROM favorite_albums)
        OR EXISTS (SELECT 1 FROM user_album_access)
        OR EXISTS (SELECT 1 FROM post_ad) THEN
        RAISE EXCEPTION ''Tables contain numeric user ids: map them to UUIDs before running this migration'';
    END IF;
END
';

ALTER TABLE post ALTER COLUMN author_id TYPE uuid USING NULL;
ALTER TABLE comment ALTER COLUMN author_id TYPE uuid USING NULL;
ALTER TABLE likes ALTER COLUMN user_id TYPE uuid USING NULL;
ALTER TABLE album ALTER COLUMN author_id TYPE uuid USING NULL;
ALTER TABLE favorite_albums ALTER COLUMN user_id TYPE uuid USING NULL;
ALTER TABLE user_album_access ALTER COLUMN user_id TYPE uuid USING NULL;
ALTER TABLE post_ad ALTER COLUMN buyer_id TYPE uuid USING NULL;
