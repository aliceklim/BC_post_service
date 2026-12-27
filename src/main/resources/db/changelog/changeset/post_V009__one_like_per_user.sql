-- Also makes finding the likes of a post or comment fast
CREATE UNIQUE INDEX likes_post_user_idx ON likes (post_id, user_id) WHERE post_id IS NOT NULL;
CREATE UNIQUE INDEX likes_comment_user_idx ON likes (comment_id, user_id) WHERE comment_id IS NOT NULL;
