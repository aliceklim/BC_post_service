package faang.school.postservice.service;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.like.LikesDto;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.messaging.achievement.ActivityChanged;
import faang.school.postservice.messaging.achievement.ActivityType;
import faang.school.postservice.messaging.notification.NotificationEvent;
import faang.school.postservice.messaging.notification.NotificationType;
import faang.school.postservice.model.Comment;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.album.Album;
import faang.school.postservice.repository.CommentRepository;
import faang.school.postservice.repository.LikeRepository;
import faang.school.postservice.repository.LikeRepository.LatestLike;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.context.ApplicationEventPublisher;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LikeServiceTest {
    private static final UUID ALICE = new UUID(0L, 1L);
    private static final UUID BOB = new UUID(0L, 2L);

    @Mock
    private LikeRepository likeRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private PostService postService;
    @Mock
    private AlbumService albumService;
    @Mock
    private ApplicationEventPublisher events;
    private final UserContext userContext = new UserContext();
    private LikeService likeService;

    @BeforeEach
    void setUp() {
        userContext.setUserId(ALICE);
        likeService = new LikeService(likeRepository, commentRepository, postService, albumService, events, userContext);
    }

    @Test
    void likesPostAsLoggedInUserAndTellsAuthor() {
        when(postService.findVisiblePost(7)).thenReturn(Optional.of(postOf(BOB)));
        when(likeRepository.likePost(7, ALICE)).thenReturn(1);
        when(likeRepository.findLatestOfPosts(List.of(7L), ALICE, 5)).thenReturn(List.of(like(7, ALICE, 1, true)));

        assertEquals(new LikesDto(7, 1, true, List.of(ALICE)), likeService.likePost(7));
        assertTold(NotificationType.POST_LIKED, 7L, null);
        verify(events).publishEvent(new ActivityChanged(ActivityType.POST_LIKES, BOB));
    }

    @Test
    void unlikingChangesTheAuthorsTotal() {
        when(postService.findVisiblePost(7)).thenReturn(Optional.of(postOf(BOB)));

        likeService.unlikePost(7);

        verify(likeRepository).unlikePost(7, ALICE);
        verify(events).publishEvent(new ActivityChanged(ActivityType.POST_LIKES, BOB));
    }

    @Test
    void likesCommentAndTellsItsAuthor() {
        Comment comment = Comment.builder().id(3).authorId(BOB).post(postOf(ALICE)).verified(true).build();
        when(commentRepository.findById(3L)).thenReturn(Optional.of(comment));
        when(likeRepository.likeComment(3, ALICE)).thenReturn(1, 0);

        likeService.likeComment(3);
        likeService.likeComment(3);

        assertTold(NotificationType.COMMENT_LIKED, 7L, 3L);
    }

    @Test
    void likesVisibleAlbumOnceAndTellsItsAuthor() {
        Album album = Album.builder().id(5L).title("Kafka").authorId(BOB).build();
        when(albumService.findVisibleAlbum(5)).thenReturn(album);
        when(albumService.keepVisible(List.of(5L))).thenReturn(List.of(5L));
        when(likeRepository.likeAlbum(5, ALICE)).thenReturn(1, 0);
        when(likeRepository.findLatestOfAlbums(List.of(5L), ALICE, 5)).thenReturn(List.of(like(5, ALICE, 1, true)));

        assertEquals(new LikesDto(5, 1, true, List.of(ALICE)), likeService.likeAlbum(5));
        likeService.likeAlbum(5);

        ArgumentCaptor<NotificationEvent> told = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(events).publishEvent(told.capture());
        assertEquals(new NotificationEvent(NotificationType.ALBUM_LIKED, BOB, ALICE, null, null, 5L, "Kafka",
                told.getValue().createdAt()), told.getValue());
    }

    @Test
    void hiddenAlbumCannotBeLikedAndSeemsToHaveNoLikes() {
        when(albumService.findVisibleAlbum(5)).thenThrow(new EntityNotFoundException("Album 5 not found"));
        when(albumService.keepVisible(List.of(5L))).thenReturn(List.of());

        assertThrows(EntityNotFoundException.class, () -> likeService.likeAlbum(5));
        assertEquals(List.of(new LikesDto(5, 0, false, List.of())), likeService.getAlbumLikes(List.of(5L)));
        verifyNoInteractions(likeRepository, events);
    }

    private void assertTold(NotificationType type, Long postId, Long commentId) {
        ArgumentCaptor<Object> all = ArgumentCaptor.forClass(Object.class);
        verify(events, atLeastOnce()).publishEvent(all.capture());
        List<NotificationEvent> told = all.getAllValues().stream()
                .filter(NotificationEvent.class::isInstance).map(NotificationEvent.class::cast).toList();
        assertEquals(1, told.size());
        assertEquals(new NotificationEvent(type, BOB, ALICE, postId, commentId, null, null, told.get(0).createdAt()), told.get(0));
    }

    @Test
    void tellsNobodyAboutRepeatedLike() {
        when(postService.findVisiblePost(7)).thenReturn(Optional.of(postOf(BOB)));
        when(likeRepository.likePost(7, ALICE)).thenReturn(0);

        likeService.likePost(7);

        verifyNoInteractions(events);
    }

    @Test
    void cannotLikeHiddenPostOrItsComments() {
        Post deleted = Post.builder().published(true).verified(true).deleted(true).build();
        when(postService.findVisiblePost(7)).thenReturn(Optional.empty());
        when(commentRepository.findById(3L)).thenReturn(Optional.of(Comment.builder().post(deleted).build()));

        assertThrows(EntityNotFoundException.class, () -> likeService.likePost(7));
        assertThrows(EntityNotFoundException.class, () -> likeService.likeComment(3));
        verifyNoInteractions(likeRepository);
    }

    @Test
    void cannotLikeCommentWithForbiddenWord() {
        Comment hidden = Comment.builder().id(3).authorId(BOB).post(postOf(ALICE)).build();
        when(commentRepository.findById(3L)).thenReturn(Optional.of(hidden));

        assertThrows(EntityNotFoundException.class, () -> likeService.likeComment(3));
        verifyNoInteractions(likeRepository);
    }

    @Test
    void answersForEveryIdAndKeepsLatestFirst() {
        when(likeRepository.findLatestOfComments(List.of(1L, 2L), ALICE, 5))
                .thenReturn(List.of(like(2, BOB, 9, true), like(2, ALICE, 9, true)));

        assertEquals(List.of(new LikesDto(1, 0, false, List.of()), new LikesDto(2, 9, true, List.of(BOB, ALICE))),
                likeService.getCommentLikes(List.of(1L, 2L)));
    }

    @Test
    void limitsNumberOfIds() {
        assertThrows(DataValidationException.class, () -> likeService.getPostLikes(List.of()));
        assertThrows(DataValidationException.class, () -> likeService.getPostLikes(Collections.nCopies(101, 1L)));
    }

    private Post postOf(UUID authorId) {
        return Post.builder().id(7L).authorId(authorId).published(true).verified(true).build();
    }

    private LatestLike like(long targetId, UUID userId, long total, boolean likedByViewer) {
        return new LatestLike() {
            @Override
            public Long getTargetId() {
                return targetId;
            }

            @Override
            public UUID getUserId() {
                return userId;
            }

            @Override
            public Long getTotal() {
                return total;
            }

            @Override
            public Boolean getLikedByViewer() {
                return likedByViewer;
            }
        };
    }
}
