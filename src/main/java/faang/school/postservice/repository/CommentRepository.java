package faang.school.postservice.repository;

import faang.school.postservice.model.Comment;
import org.springframework.data.domain.Example;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface CommentRepository extends CrudRepository<Comment, Long> {

    @Query("SELECT c FROM Comment c WHERE c.post.id = :postId")
    List<Comment> findAllByPostId(long postId);

    @Query("SELECT c FROM Comment c WHERE c.verified IS NULL")
    List<Comment> findUnverifiedComments();

    @Query("""
            SELECT COUNT(c) FROM Comment c
            WHERE c.post.authorId = :authorId AND c.post.published = true AND c.post.deleted = false
            AND c.authorId <> :authorId
            """)
    long countFromOthersOnPostsOf(UUID authorId);

    Page<Comment> findAllByPostId(Long postId, Pageable pageable);
}