package faang.school.postservice.repository;

import faang.school.postservice.dto.comment.CommentCountDto;
import faang.school.postservice.model.Comment;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface CommentRepository extends CrudRepository<Comment, Long> {

    @Query("SELECT c FROM Comment c WHERE c.post.id = :postId")
    List<Comment> findAllByPostId(long postId);

    /** Comments are checked when they are saved, so these are only the ones from before that. */
    @Query("SELECT c FROM Comment c WHERE c.verifiedDate IS NULL AND c.id > :afterId ORDER BY c.id")
    List<Comment> findUnchecked(long afterId, Pageable pageable);

    /** Does nothing when the comment was deleted or edited in the meantime. */
    @Modifying
    @Query("""
            UPDATE Comment c SET c.verified = :verified, c.verifiedDate = :checkedAt
            WHERE c.id = :id AND c.content = :content
            """)
    void saveCheck(long id, String content, boolean verified, LocalDateTime checkedAt);

    @Query("""
            SELECT COUNT(c) FROM Comment c
            WHERE c.post.authorId = :authorId AND c.post.published = true AND c.post.deleted = false
            AND c.post.verified = true AND c.verified = true AND c.authorId <> :authorId
            """)
    long countFromOthersOnPostsOf(UUID authorId);

    /** Leaves out hidden comments of others. */
    @Query("SELECT c FROM Comment c WHERE c.post.id = :postId AND (c.verified = true OR c.authorId = :viewerId)")
    Page<Comment> findAllOnPost(long postId, UUID viewerId, Pageable pageable);

    /** Leaves out hidden comments, and posts that are hidden, deleted, drafts or without comments. */
    @Query("""
            SELECT new faang.school.postservice.dto.comment.CommentCountDto(c.post.id, COUNT(c)) FROM Comment c
            WHERE c.post.id IN (:postIds) AND c.post.published = true AND c.post.deleted = false
            AND c.post.verified = true AND c.verified = true
            GROUP BY c.post.id
            """)
    List<CommentCountDto> countOnPosts(Collection<Long> postIds);
}