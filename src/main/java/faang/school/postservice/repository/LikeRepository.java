package faang.school.postservice.repository;

import faang.school.postservice.model.Like;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface LikeRepository extends CrudRepository<Like, Long> {

    /** Returns 0 when the user already likes the post. Safe when the same request arrives twice at once. */
    @Modifying
    @Query(value = "INSERT INTO likes (post_id, user_id) VALUES (:postId, :userId) ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int likePost(long postId, UUID userId);

    @Modifying
    @Query(value = "INSERT INTO likes (comment_id, user_id) VALUES (:commentId, :userId) ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int likeComment(long commentId, UUID userId);

    @Modifying
    @Query(value = "INSERT INTO likes (album_id, user_id) VALUES (:albumId, :userId) ON CONFLICT DO NOTHING",
            nativeQuery = true)
    int likeAlbum(long albumId, UUID userId);

    @Modifying
    @Query("DELETE FROM Like l WHERE l.post.id = :postId AND l.userId = :userId")
    void unlikePost(long postId, UUID userId);

    @Modifying
    @Query("DELETE FROM Like l WHERE l.comment.id = :commentId AND l.userId = :userId")
    void unlikeComment(long commentId, UUID userId);

    @Modifying
    @Query("DELETE FROM Like l WHERE l.albumId = :albumId AND l.userId = :userId")
    void unlikeAlbum(long albumId, UUID userId);

    @Query("""
            SELECT COUNT(l) FROM Like l
            WHERE l.post.authorId = :authorId AND l.post.published = true AND l.post.deleted = false
            AND l.post.verified = true AND l.userId <> :authorId
            """)
    long countFromOthersOnPostsOf(UUID authorId);

    /** One row for each of the latest people who like the posts. Leaves out drafts and deleted posts. */
    @Query(value = """
            SELECT * FROM (
                SELECT l.post_id AS "targetId", l.user_id AS "userId",
                       COUNT(*) OVER (PARTITION BY l.post_id) AS "total",
                       BOOL_OR(l.user_id = :viewerId) OVER (PARTITION BY l.post_id) AS "likedByViewer",
                       ROW_NUMBER() OVER (PARTITION BY l.post_id ORDER BY l.id DESC) AS "place"
                FROM likes l
                JOIN post p ON p.id = l.post_id AND p.published AND NOT p.deleted
                    AND (p.verified OR p.author_id = :viewerId)
                WHERE l.post_id IN (:ids)) latest
            WHERE "place" <= :limit
            ORDER BY "targetId", "place"
            """, nativeQuery = true)
    List<LatestLike> findLatestOfPosts(Collection<Long> ids, UUID viewerId, int limit);

    @Query(value = """
            SELECT * FROM (
                SELECT l.comment_id AS "targetId", l.user_id AS "userId",
                       COUNT(*) OVER (PARTITION BY l.comment_id) AS "total",
                       BOOL_OR(l.user_id = :viewerId) OVER (PARTITION BY l.comment_id) AS "likedByViewer",
                       ROW_NUMBER() OVER (PARTITION BY l.comment_id ORDER BY l.id DESC) AS "place"
                FROM likes l
                JOIN comment c ON c.id = l.comment_id AND (c.verified OR c.author_id = :viewerId)
                JOIN post p ON p.id = c.post_id AND p.published AND NOT p.deleted
                    AND (p.verified OR p.author_id = :viewerId)
                WHERE l.comment_id IN (:ids)) latest
            WHERE "place" <= :limit
            ORDER BY "targetId", "place"
            """, nativeQuery = true)
    List<LatestLike> findLatestOfComments(Collection<Long> ids, UUID viewerId, int limit);

    /** Does not check who may see the albums. */
    @Query(value = """
            SELECT * FROM (
                SELECT l.album_id AS "targetId", l.user_id AS "userId",
                       COUNT(*) OVER (PARTITION BY l.album_id) AS "total",
                       BOOL_OR(l.user_id = :viewerId) OVER (PARTITION BY l.album_id) AS "likedByViewer",
                       ROW_NUMBER() OVER (PARTITION BY l.album_id ORDER BY l.id DESC) AS "place"
                FROM likes l
                WHERE l.album_id IN (:ids)) latest
            WHERE "place" <= :limit
            ORDER BY "targetId", "place"
            """, nativeQuery = true)
    List<LatestLike> findLatestOfAlbums(Collection<Long> ids, UUID viewerId, int limit);

    interface LatestLike {
        Long getTargetId();

        UUID getUserId();

        Long getTotal();

        Boolean getLikedByViewer();
    }
}
