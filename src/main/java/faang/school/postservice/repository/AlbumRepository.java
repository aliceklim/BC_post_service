package faang.school.postservice.repository;

import faang.school.postservice.model.album.Album;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Posts that were deleted stay in the table, but no query here counts or returns them. */
@Repository
public interface AlbumRepository extends JpaRepository<Album, Long> {

    List<Album> findAllByAuthorIdOrderByCreatedAtDescIdDesc(UUID authorId);

    long countByAuthorId(UUID authorId);

    /** Changes to the same album wait for each other, so together they can't exceed a limit. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Album a WHERE a.id = :albumId")
    Optional<Album> findAndLock(long albumId);

    /** Leaves out hidden posts of others. */
    @Query(nativeQuery = true, value = """
            SELECT pa.album_id AS albumId, COUNT(*) AS posts FROM post_album pa
            JOIN post p ON p.id = pa.post_id AND p.published AND NOT p.deleted
                AND (p.verified OR p.author_id = :viewerId)
            WHERE pa.album_id IN (:albumIds)
            GROUP BY pa.album_id
            """)
    List<AlbumSize> countPosts(Collection<Long> albumIds, UUID viewerId);

    @Query(nativeQuery = true, value = """
            SELECT a.id FROM album a
            JOIN post_album pa ON pa.album_id = a.id
            WHERE a.author_id = :authorId AND pa.post_id = :postId
            """)
    List<Long> findAlbumIdsWithPost(UUID authorId, long postId);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO post_album (album_id, post_id) VALUES (:albumId, :postId) ON CONFLICT DO NOTHING
            """)
    void addPost(long albumId, long postId);

    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM post_album WHERE album_id = :albumId AND post_id = :postId")
    void removePost(long albumId, long postId);

    interface AlbumSize {
        long getAlbumId();

        long getPosts();
    }
}
