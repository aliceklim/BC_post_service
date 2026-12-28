-- The old file table was never used: its Java class asked for a column that does not exist.
DROP TABLE file_resource;

CREATE TABLE post_picture
(
    -- The file name in the storage. Never used again for another picture.
    id      UUID PRIMARY KEY,
    post_id BIGINT NOT NULL REFERENCES post (id) ON DELETE CASCADE,
    -- Pictures are shown in the order they were added
    place   BIGINT GENERATED ALWAYS AS IDENTITY
);

CREATE INDEX post_picture_post_idx ON post_picture (post_id, place);
