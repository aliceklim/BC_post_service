package faang.school.postservice.service.picture;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.exception.ActionNotPermittedException;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.exception.StorageException;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.PostPicture;
import faang.school.postservice.repository.PostPictureRepository;
import faang.school.postservice.repository.PostRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;
import java.util.UUID;

/** Authors add pictures to their own posts. Whoever may see a post may see its pictures. */
@Slf4j
@Service
@RequiredArgsConstructor
public class PostPictureService {
    static final int MAX_FILE_SIZE = 5 * 1024 * 1024;
    static final int MAX_PICTURES = 4;

    private final PictureProcessor processor;
    private final PictureStorage storage;
    private final PostRepository postRepository;
    private final PostPictureRepository pictureRepository;
    private final UserContext userContext;
    private final TransactionTemplate transaction;

    public byte[] get(long postId, UUID pictureId, PictureSize size) {
        visible(postRepository.findById(postId), postId);
        if (!pictureRepository.existsByIdAndPostId(pictureId, postId)) {
            throw pictureNotFound();
        }
        return storage.find(postId, pictureId, size).orElseThrow(PostPictureService::pictureNotFound);
    }

    /** Returns the ID of the new picture. */
    public UUID add(long postId, InputStream upload) throws IOException {
        checkRoomForPicture(own(postRepository.findById(postId), postId));
        byte[] file = upload.readNBytes(MAX_FILE_SIZE + 1);
        if (file.length > MAX_FILE_SIZE) {
            throw new DataValidationException("A picture can be at most 5 MB");
        }
        UUID pictureId = UUID.randomUUID();
        try {
            // Not inside the transaction, so that the database never waits for the file storage
            storage.save(postId, pictureId, processor.process(file));
            transaction.executeWithoutResult(status -> {
                // The post may have changed during the upload
                checkRoomForPicture(own(postRepository.findAndLock(postId), postId));
                pictureRepository.save(new PostPicture(pictureId, postId));
            });
        } catch (DataValidationException | EntityNotFoundException | StorageException e) {
            deleteFiles(postId, pictureId);
            throw e;
        }
        return pictureId;
    }

    public void delete(long postId, UUID pictureId) {
        own(postRepository.findById(postId), postId);
        Integer deleted = transaction.execute(status -> pictureRepository.deletePicture(pictureId, postId));
        if (deleted == null || deleted == 0) {
            throw pictureNotFound();
        }
        deleteFiles(postId, pictureId);
    }

    private void checkRoomForPicture(Post post) {
        if (pictureRepository.countByPostId(post.getId()) >= MAX_PICTURES) {
            throw new DataValidationException(String.format("A post can have at most %d pictures", MAX_PICTURES));
        }
    }

    /** Authors also see their own drafts. Posts that others may not see look the same as posts that do not exist. */
    private Post visible(Optional<Post> post, long postId) {
        return post.filter(found -> !found.isDeleted() && (isOwn(found) || found.isVisibleTo(userContext.getUserId())))
                .orElseThrow(() -> new EntityNotFoundException(String.format("PostID: %d, doesn't exist", postId)));
    }

    private Post own(Optional<Post> found, long postId) {
        Post post = visible(found, postId);
        if (!isOwn(post)) {
            throw new ActionNotPermittedException("Only the author can change the pictures of a post");
        }
        return post;
    }

    private boolean isOwn(Post post) {
        return userContext.getUserId().equals(post.getAuthorId());
    }

    /** No post uses these files, so a failure here must not fail the request. */
    private void deleteFiles(long postId, UUID pictureId) {
        try {
            storage.delete(postId, pictureId);
        } catch (StorageException e) {
            log.warn("Could not delete picture {} of post {}", pictureId, postId, e);
        }
    }

    private static EntityNotFoundException pictureNotFound() {
        return new EntityNotFoundException("Picture not found");
    }
}
