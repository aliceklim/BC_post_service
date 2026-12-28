package faang.school.postservice.repository;

import faang.school.postservice.model.Post;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
public interface PostRepository extends CrudRepository<Post, Long> {

    List<Post> findByAuthorId(UUID authorId);

    long countByAuthorIdAndPublishedTrueAndDeletedFalseAndVerifiedTrue(UUID authorId);

    List<Post> findByProjectId(long projectId);

    @Query("SELECT p FROM Post p LEFT JOIN FETCH p.likes WHERE p.projectId = :projectId")
    List<Post> findByProjectIdWithLikes(long projectId);

    @Query("SELECT p FROM Post p LEFT JOIN FETCH p.likes WHERE p.authorId = :authorId")
    List<Post> findByAuthorIdWithLikes(UUID authorId);

    @Query("SELECT p FROM Post p WHERE p.published = false AND p.deleted = false AND p.scheduledAt <= CURRENT_TIMESTAMP")
    List<Post> findReadyToPublish();

    @Query("SELECT p FROM Post p WHERE p.published = false AND p.deleted = false")
    List<Post> findNotPublishedAndNotDeleted();

    @Query(value = "SELECT p FROM Post p JOIN p.hashtags h WHERE h.id = :hashtagId", nativeQuery = true)
    List<Post> findByHashtagId(Long hashtagId);

    Page<Post> findByHashtagsContent(String content, Pageable pageable);

    /** Posts are checked when they are saved, so these are only the ones from before that. */
    @Query("SELECT p FROM Post p WHERE p.verifiedDate IS NULL")
    List<Post> findNotVerified();

    /** Changes to the pictures of the same post wait for each other, so together they can't exceed the limit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Post p WHERE p.id = :postId")
    Optional<Post> findAndLock(long postId);

    @Query("SELECT p FROM Post p WHERE p.id = :postId AND p.published = true AND p.deleted = false")
    Optional<Post> findPublishedAndNotDeletedBy(long postId);

    @Query("SELECT p FROM Post p WHERE p.authorId IN (:followeesIds) AND p.published = true AND p.deleted = false " +
            "AND p.verified = true ORDER BY p.publishedAt DESC LIMIT :limit")
    List<Post> findSortedPostsByAuthorIdsAndLimit(@Param("followeesIds") List<UUID> followeesIds,
                                                  @Param("limit") long limit);

    @Query("SELECT p FROM Post p WHERE p.authorId IN (:followees) AND p.deleted = false " +
            "AND p.verified = true AND p.publishedAt < :lastPostDate ORDER BY p.publishedAt DESC LIMIT :limit")
    List<Post> findSortedPostsFromPostDateAndAuthorsLimit(@Param("followees") List<UUID> followees,
                                                          @Param("lastPostDate") LocalDateTime lastPostDate,
                                                          @Param("limit") int limit);

    @Query("SELECT p.id FROM Post p WHERE p.id IN (:postIds) AND p.published = true AND p.deleted = false " +
            "AND p.verified = true")
    Set<Long> findIdsVisibleToEveryone(Collection<Long> postIds);

    @Query("UPDATE Post SET views = views + 1 WHERE id = :postId")
    @Modifying
    void incrementPostViewByPostId(@Param("postId") long postId);

    /** Without drafts, deleted posts and hidden posts of others, the newest first. */
    @Query(nativeQuery = true, value = """
            SELECT p.* FROM post p
            JOIN post_album pa ON pa.post_id = p.id
            WHERE pa.album_id = :albumId AND p.published AND NOT p.deleted
            AND (p.verified OR p.author_id = :viewerId)
            ORDER BY p.published_at DESC, p.id DESC
            """)
    List<Post> findAllInAlbum(long albumId, UUID viewerId);
}
