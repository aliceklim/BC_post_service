package faang.school.postservice.repository;

import faang.school.postservice.model.PostPicture;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface PostPictureRepository extends JpaRepository<PostPicture, UUID> {
    long countByPostId(long postId);

    boolean existsByIdAndPostId(UUID id, long postId);

    List<PostPicture> findAllByPostIdInOrderByPlace(Collection<Long> postIds);

    @Modifying
    @Query("DELETE FROM PostPicture p WHERE p.id = :id AND p.postId = :postId")
    int deletePicture(UUID id, long postId);
}
