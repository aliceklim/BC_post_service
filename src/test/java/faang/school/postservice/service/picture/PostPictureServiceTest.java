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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PostPictureServiceTest {
    private static final UUID ALICE = new UUID(0L, 1L);
    private static final UUID BOB = new UUID(0L, 2L);
    private static final UUID PICTURE = new UUID(0L, 3L);
    private static final long POST = 7;

    private final Post post = Post.builder().id(POST).authorId(ALICE).published(true).verified(true).build();
    private final byte[] file = {1, 2, 3};
    private final Map<PictureSize, byte[]> processed = Map.of(PictureSize.SMALL, new byte[]{4});
    private final UserContext userContext = new UserContext();

    @Mock
    private PictureProcessor processor;
    @Mock
    private PictureStorage storage;
    @Mock
    private PostRepository postRepository;
    @Mock
    private PostPictureRepository pictureRepository;
    @Mock
    private PlatformTransactionManager transactionManager;
    private PostPictureService service;

    @BeforeEach
    void setUp() {
        service = new PostPictureService(processor, storage, postRepository, pictureRepository, userContext,
                new TransactionTemplate(transactionManager));
        userContext.setUserId(ALICE);
        when(postRepository.findById(POST)).thenReturn(Optional.of(post));
        when(postRepository.findAndLock(POST)).thenReturn(Optional.of(post));
        when(processor.process(file)).thenReturn(processed);
        when(pictureRepository.existsByIdAndPostId(PICTURE, POST)).thenReturn(true);
        when(storage.find(POST, PICTURE, PictureSize.SMALL)).thenReturn(Optional.of(file));
    }

    @Test
    void addsPictureToOwnPost() throws IOException {
        UUID pictureId = service.add(POST, new ByteArrayInputStream(file));

        verify(storage).save(POST, pictureId, processed);
        verify(pictureRepository).save(new PostPicture(pictureId, POST));
        verify(storage, never()).delete(anyLong(), any());
    }

    @Test
    void onlyAuthorChangesPictures() {
        userContext.setUserId(BOB);

        assertThrows(ActionNotPermittedException.class, () -> service.add(POST, new ByteArrayInputStream(file)));
        assertThrows(ActionNotPermittedException.class, () -> service.delete(POST, PICTURE));
        verifyNoInteractions(storage, pictureRepository);
    }

    @Test
    void picturesAreAsPrivateAsTheirPost() {
        userContext.setUserId(BOB);
        assertArrayEquals(file, service.get(POST, PICTURE, PictureSize.SMALL));

        post.setPublished(false);
        assertHiddenFrom(BOB);
        assertVisibleTo(ALICE);

        post.setPublished(true);
        post.setVerified(false);
        assertHiddenFrom(BOB);
        assertVisibleTo(ALICE);

        post.setDeleted(true);
        assertHiddenFrom(ALICE);
    }

    @Test
    void doesNotShowPictureOfAnotherPost() {
        when(pictureRepository.existsByIdAndPostId(PICTURE, POST)).thenReturn(false);

        assertThrows(EntityNotFoundException.class, () -> service.get(POST, PICTURE, PictureSize.SMALL));
        verifyNoInteractions(storage);
    }

    @Test
    void refusesFifthPictureAlsoWhenTheFourthCameDuringTheUpload() {
        when(pictureRepository.countByPostId(POST)).thenReturn(4L);
        assertThrows(DataValidationException.class, () -> service.add(POST, new ByteArrayInputStream(file)));
        verifyNoInteractions(storage);

        when(pictureRepository.countByPostId(POST)).thenReturn(3L, 4L);
        assertThrows(DataValidationException.class, () -> service.add(POST, new ByteArrayInputStream(file)));
        verify(pictureRepository, never()).save(any());
        verify(storage).delete(eq(POST), any());
    }

    @Test
    void refusesBigFiles() {
        byte[] big = new byte[PostPictureService.MAX_FILE_SIZE + 1];

        assertThrows(DataValidationException.class, () -> service.add(POST, new ByteArrayInputStream(big)));
        verifyNoInteractions(processor, storage);
    }

    @Test
    void savesNothingWhenStorageFails() {
        doThrow(new StorageException("down", null)).when(storage).save(eq(POST), any(), any());

        assertThrows(StorageException.class, () -> service.add(POST, new ByteArrayInputStream(file)));
        verify(pictureRepository, never()).save(any());
    }

    @Test
    void deletesPictureEvenWhenFilesCannotBeDeleted() {
        when(pictureRepository.deletePicture(PICTURE, POST)).thenReturn(1, 0);
        doThrow(new StorageException("down", null)).when(storage).delete(POST, PICTURE);

        service.delete(POST, PICTURE);

        assertThrows(EntityNotFoundException.class, () -> service.delete(POST, PICTURE));
        verify(storage).delete(POST, PICTURE);
    }

    private void assertHiddenFrom(UUID userId) {
        userContext.setUserId(userId);
        assertThrows(EntityNotFoundException.class, () -> service.get(POST, PICTURE, PictureSize.SMALL));
    }

    private void assertVisibleTo(UUID userId) {
        userContext.setUserId(userId);
        assertArrayEquals(file, service.get(POST, PICTURE, PictureSize.SMALL));
    }
}
