package faang.school.postservice.service;

import faang.school.postservice.client.UserServiceClient;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.album.AlbumDto;
import faang.school.postservice.dto.album.SaveAlbumDto;
import faang.school.postservice.dto.user.UserDto;
import faang.school.postservice.exception.ActionNotPermittedException;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.mapper.PostMapper;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.album.Album;
import faang.school.postservice.model.album.AlbumVisibility;
import faang.school.postservice.repository.AlbumRepository;
import faang.school.postservice.repository.AlbumRepository.AlbumSize;
import faang.school.postservice.repository.PostRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static faang.school.postservice.model.album.AlbumVisibility.ALL_USERS;
import static faang.school.postservice.model.album.AlbumVisibility.ONLY_AUTHOR;
import static faang.school.postservice.model.album.AlbumVisibility.ONLY_SUBSCRIBERS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlbumServiceTest {
    private static final UUID ALICE = new UUID(0L, 1L);
    private static final UUID BOB = new UUID(0L, 2L);
    private static final SaveAlbumDto KAFKA = new SaveAlbumDto(" Kafka ", " ", ALL_USERS);

    @Mock
    private AlbumRepository albumRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private PostMapper postMapper;
    @Mock
    private UserServiceClient userServiceClient;
    private final UserContext userContext = new UserContext();
    private AlbumService service;

    @BeforeEach
    void setUp() {
        service = new AlbumService(albumRepository, postRepository, postMapper, userServiceClient, userContext);
        userContext.setUserId(ALICE);
        when(albumRepository.saveAndFlush(any())).thenAnswer(call -> {
            Album album = call.getArgument(0);
            album.setId(1L);
            return album;
        });
    }

    @Test
    void createsAlbumForLoggedInUser() {
        AlbumDto created = service.create(KAFKA);

        assertEquals("Kafka", created.title());
        assertNull(created.description());
        assertEquals(ALICE, created.authorId());
        assertEquals(0, created.postCount());
    }

    @Test
    void refusesSameTitleAndTooManyAlbums() {
        doThrow(new DataIntegrityViolationException("duplicate")).when(albumRepository).saveAndFlush(any());
        assertEquals("You already have an album with this title",
                assertThrows(DataValidationException.class, () -> service.create(KAFKA)).getMessage());

        when(albumRepository.countByAuthorId(ALICE)).thenReturn(100L);
        assertEquals("You can have at most 100 albums",
                assertThrows(DataValidationException.class, () -> service.create(KAFKA)).getMessage());
    }

    @Test
    void showsStrangersOnlyPublicAlbums() {
        givenAlbumsOfBob();
        followersOfBob(List.of());

        assertEquals(List.of(1L), service.getAlbumsOf(BOB).stream().map(AlbumDto::id).toList());
        assertThrows(EntityNotFoundException.class, () -> service.getAlbum(2));
        assertThrows(EntityNotFoundException.class, () -> service.getPosts(2));
        assertThrows(EntityNotFoundException.class, () -> service.getPosts(3));
    }

    @Test
    void showsFollowersTheirAlbumsButNotPrivateOnes() {
        givenAlbumsOfBob();
        followersOfBob(List.of(ALICE));

        assertEquals(List.of(1L, 2L), service.getAlbumsOf(BOB).stream().map(AlbumDto::id).toList());
        assertEquals(2, service.getAlbum(2).id());
        assertThrows(EntityNotFoundException.class, () -> service.getAlbum(3));
    }

    @Test
    void keepsOnlyVisibleAlbums() {
        givenAlbumsOfBob();
        List<Long> ids = List.of(1L, 2L, 3L);
        when(albumRepository.findAllById(ids))
                .thenReturn(List.of(album(1, ALL_USERS), album(2, ONLY_SUBSCRIBERS), album(3, ONLY_AUTHOR)));

        followersOfBob(List.of());
        assertEquals(List.of(1L), service.keepVisible(ids));
        followersOfBob(List.of(ALICE));
        assertEquals(List.of(1L, 2L), service.keepVisible(ids));
        userContext.setUserId(BOB);
        assertEquals(ids, service.keepVisible(ids));
    }

    @Test
    void showsAuthorEverythingWithoutAskingForFollowers() {
        givenAlbumsOfBob();
        userContext.setUserId(BOB);

        assertEquals(3, service.getAlbumsOf(BOB).size());
        assertEquals(3, service.getAlbum(3).id());
        assertEquals(2, service.getAlbum(2).id());
        verifyNoInteractions(userServiceClient);
    }

    @Test
    void onlyAuthorCanChangeAlbum() {
        givenAlbumsOfBob();
        followersOfBob(List.of());

        assertThrows(ActionNotPermittedException.class, () -> service.update(1, KAFKA));
        assertThrows(ActionNotPermittedException.class, () -> service.delete(1));
        assertThrows(ActionNotPermittedException.class, () -> service.addPost(1, 7));
        assertThrows(ActionNotPermittedException.class, () -> service.removePost(1, 7));
        // Does not even tell that the private album exists
        assertThrows(EntityNotFoundException.class, () -> service.delete(3));

        verify(albumRepository, never()).saveAndFlush(any());
        verify(albumRepository, never()).delete(any());
        verify(albumRepository, never()).addPost(anyLong(), anyLong());
        verify(albumRepository, never()).removePost(anyLong(), anyLong());
    }

    @Test
    void addsOnlyOwnPublishedPosts() {
        givenAlbumsOfBob();
        userContext.setUserId(BOB);
        when(postRepository.findPublishedAndNotDeletedBy(7)).thenReturn(post(7, BOB));
        when(postRepository.findPublishedAndNotDeletedBy(8)).thenReturn(post(8, ALICE));

        service.addPost(1, 7);
        verify(albumRepository).addPost(1, 7);

        assertThrows(ActionNotPermittedException.class, () -> service.addPost(1, 8));
        // A draft, a deleted post or an unknown one
        assertThrows(EntityNotFoundException.class, () -> service.addPost(1, 9));
        verify(albumRepository, never()).addPost(1, 8);
        verify(albumRepository, never()).addPost(1, 9);
    }

    @Test
    void refusesTooManyPosts() {
        givenAlbumsOfBob();
        userContext.setUserId(BOB);
        when(postRepository.findPublishedAndNotDeletedBy(7)).thenReturn(post(7, BOB));

        when(albumRepository.countPosts(List.of(1L), BOB)).thenReturn(List.of(size(1, 100)));
        service.addPost(1, 7);
        when(albumRepository.countPosts(List.of(1L), BOB)).thenReturn(List.of(size(1, 101)));
        assertThrows(DataValidationException.class, () -> service.addPost(1, 7));
    }

    private void givenAlbumsOfBob() {
        List<Album> albums = List.of(album(1, ALL_USERS), album(2, ONLY_SUBSCRIBERS), album(3, ONLY_AUTHOR));
        when(albumRepository.findAllByAuthorIdOrderByCreatedAtDescIdDesc(BOB)).thenReturn(albums);
        for (Album album : albums) {
            when(albumRepository.findById(album.getId())).thenReturn(Optional.of(album));
            when(albumRepository.findAndLock(album.getId())).thenReturn(Optional.of(album));
        }
    }

    private void followersOfBob(List<UUID> followerIds) {
        when(userServiceClient.getUser(BOB)).thenReturn(UserDto.builder().id(BOB).followerIds(followerIds).build());
    }

    private static Album album(long id, AlbumVisibility visibility) {
        return Album.builder().id(id).title("Album " + id).authorId(BOB).visibility(visibility).build();
    }

    private static Optional<Post> post(long id, UUID authorId) {
        return Optional.of(Post.builder().id(id).authorId(authorId).published(true).build());
    }

    private static AlbumSize size(long albumId, long posts) {
        return new AlbumSize() {
            @Override
            public long getAlbumId() {
                return albumId;
            }

            @Override
            public long getPosts() {
                return posts;
            }
        };
    }
}
