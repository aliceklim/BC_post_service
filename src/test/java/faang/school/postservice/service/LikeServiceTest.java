package faang.school.postservice.service;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.like.LikeEventDto;
import faang.school.postservice.dto.like.LikesDto;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.messaging.publisher.LikeEventPublisher;
import faang.school.postservice.model.Comment;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.CommentRepository;
import faang.school.postservice.repository.LikeRepository;
import faang.school.postservice.repository.LikeRepository.LatestLike;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
    private LikeEventPublisher likeEventPublisher;
    private final UserContext userContext = new UserContext();
    private LikeService likeService;

    @BeforeEach
    void setUp() {
        userContext.setUserId(ALICE);
        likeService = new LikeService(likeRepository, commentRepository, postService, likeEventPublisher, userContext);
    }

    @Test
    void likesPostAsLoggedInUserAndTellsAuthor() {
        when(postService.findAlreadyPublishedAndNotDeletedPost(7)).thenReturn(Optional.of(postOf(BOB)));
        when(likeRepository.likePost(7, ALICE)).thenReturn(1);
        when(likeRepository.findLatestOfPosts(List.of(7L), ALICE, 5)).thenReturn(List.of(like(7, ALICE, 1, true)));

        assertEquals(new LikesDto(7, 1, true, List.of(ALICE)), likeService.likePost(7));
        verify(likeEventPublisher).publish(new LikeEventDto(ALICE, BOB, 7L));
    }

    @Test
    void tellsNobodyAboutRepeatedLikeOrOwnPost() {
        when(postService.findAlreadyPublishedAndNotDeletedPost(7)).thenReturn(Optional.of(postOf(BOB)));
        when(postService.findAlreadyPublishedAndNotDeletedPost(8)).thenReturn(Optional.of(postOf(ALICE)));
        when(likeRepository.likePost(7, ALICE)).thenReturn(0);
        when(likeRepository.likePost(8, ALICE)).thenReturn(1);

        likeService.likePost(7);
        likeService.likePost(8);

        verifyNoInteractions(likeEventPublisher);
    }

    @Test
    void cannotLikeHiddenPostOrItsComments() {
        Post deleted = Post.builder().published(true).deleted(true).build();
        when(postService.findAlreadyPublishedAndNotDeletedPost(7)).thenReturn(Optional.empty());
        when(commentRepository.findById(3L)).thenReturn(Optional.of(Comment.builder().post(deleted).build()));

        assertThrows(EntityNotFoundException.class, () -> likeService.likePost(7));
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
        return Post.builder().authorId(authorId).published(true).build();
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
