package faang.school.postservice.service;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import faang.school.postservice.exception.ActionNotPermittedException;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.comment.CommentCountDto;
import faang.school.postservice.dto.comment.CommentDto;
import faang.school.postservice.dto.kafka.CommentPostEvent;
import faang.school.postservice.dto.kafka.EventAction;
import faang.school.postservice.dto.redis.CommentEventDto;
import faang.school.postservice.dto.user.UserDto;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.mapper.CommentMapper;
import faang.school.postservice.mapper.CommentMapperImpl;
import faang.school.postservice.mapper.redis.RedisCommentMapper;
import faang.school.postservice.mapper.redis.RedisCommentMapperImpl;
import faang.school.postservice.messaging.achievement.ActivityChanged;
import faang.school.postservice.messaging.achievement.ActivityType;
import faang.school.postservice.messaging.notification.NotificationEvent;
import faang.school.postservice.messaging.notification.NotificationType;
import faang.school.postservice.messaging.publisher.KafkaCommentProducer;
import static org.mockito.ArgumentMatchers.argThat;
import faang.school.postservice.model.Comment;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.CommentRepository;
import faang.school.postservice.service.moderation.ModerationDictionary;
import faang.school.postservice.service.redis.CommentEventPublisher;
import faang.school.postservice.validator.CommentValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.springframework.context.ApplicationEventPublisher;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;

import java.time.LocalDateTime;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class CommentServiceTest {
    @Mock
    private PostService postService;
    @Mock
    private RedisCacheService redisCacheService;
    @Mock
    private UserContext userContext;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private CommentEventPublisher redisCommentEventPublisher;
    @Mock
    private KafkaCommentProducer kafkaCommentEventPublisher;
    @Mock
    private ApplicationEventPublisher events;
    @Spy
    private CommentMapper commentMapper = new CommentMapperImpl();
    @Spy
    private RedisCommentMapper redisCommentMapper = new RedisCommentMapperImpl();
    @Mock
    private CommentValidator commentValidator;
    @Spy
    private ModerationDictionary moderationDictionary = new ModerationDictionary();
    @InjectMocks
    private CommentService commentService;
    private CommentDto commentCreateDto;
    private CommentDto commentUpdateDto;
    private Comment comment;
    private CommentEventDto commentEventDto;
    private CommentPostEvent commentPostEvent;
    private UserDto userDto;
    private Post post;
    private final UUID authorId = new UUID(0L, 1L);
    private final UUID postAuthorId = new UUID(0L, 2L);
    private final Long postId = 1L;
    private final Long commentId = 1L;
    private final LocalDateTime currentTime = LocalDateTime.now();

    @BeforeEach
    void setUp() {
        moderationDictionary.setObsceneWordsDictionary(Set.of("shit"));
        post = Post.builder()
                .id(postId)
                .authorId(postAuthorId)
                .build();
        commentCreateDto = CommentDto.builder()
                .content("content")
                .authorId(authorId)
                .postId(postId)
                .build();
        commentUpdateDto = CommentDto.builder()
                .id(commentId)
                .content("update content")
                .authorId(authorId)
                .postId(postId)
                .build();
        comment = Comment.builder()
                .id(commentId)
                .content("content")
                .authorId(authorId)
                .post(post)
                .createdAt(currentTime)
                .verified(true)
                .build();
        commentEventDto = CommentEventDto.builder()
                .commentId(commentId)
                .authorId(authorId)
                .postId(postId)
                .createdAt(currentTime)
                .build();
        commentPostEvent = CommentPostEvent.builder()
                .postId(postId)
                .commentDto(redisCommentMapper.toDto(comment))
                .eventAction(EventAction.CREATE)
                .build();
        userDto = UserDto.builder()
                .id(authorId)
                .build();

    }

    @Test
    void createCommentSuccessfulTest(){
        when(postService.findVisiblePost(postId))
                .thenReturn(Optional.of(post));
        when(commentRepository.save(any(Comment.class))).thenReturn(comment);
        when(redisCacheService.findUserBy(authorId)).thenReturn(userDto);

        CommentDto result = commentService.create(commentCreateDto);

        assertEquals(commentMapper.toDto(comment), result);
        verify(postService).findVisiblePost(postId);
        verify(commentRepository).save(any(Comment.class));
        verify(redisCommentEventPublisher).publish(commentEventDto);
        verify(kafkaCommentEventPublisher).publish(commentPostEvent);
        verify(redisCacheService).findUserBy(authorId);
        verify(redisCacheService).updateOrCacheUser(userDto);
        verify(events).publishEvent(argThat((Object sent) -> sent instanceof NotificationEvent event && event.type() == NotificationType.POST_COMMENTED
                && event.actorId().equals(authorId) && event.receiverId().equals(postAuthorId)
                && event.postId().equals(postId) && event.commentId().equals(commentId)));
        verify(events).publishEvent(new ActivityChanged(ActivityType.POST_COMMENTS, postAuthorId));
    }

    @Test
    void createCommentPostNotPublishedTest(){
        when(postService.findVisiblePost(commentCreateDto.getPostId())).thenReturn(Optional.empty());
        EntityNotFoundException exception = assertThrows(EntityNotFoundException.class, () -> {
            commentService.create(commentCreateDto);
        });

        assertEquals("PostID 1 not published yet or already deleted", exception.getMessage());
    }

    @Test
    void updateCommentTest() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));

        CommentDto result = commentService.update(commentUpdateDto);

        assertEquals("update content", result.getContent());
        assertNotNull(result.getEditedAt());
        assertFalse(result.isHidden());
        assertNotNull(comment.getVerifiedDate());

        verify(commentRepository).findById(commentId);
        verify(kafkaCommentEventPublisher).publish(any(CommentPostEvent.class));
    }

    @Test
    void countsCommentsOfEveryPostInTheAskedOrder() {
        when(commentRepository.countOnPosts(List.of(3L, 1L, 2L))).thenReturn(List.of(new CommentCountDto(2, 5)));

        assertEquals(List.of(new CommentCountDto(3, 0), new CommentCountDto(1, 0), new CommentCountDto(2, 5)),
                commentService.getCounts(List.of(3L, 1L, 2L)));
        assertThrows(DataValidationException.class, () -> commentService.getCounts(List.of()));
    }

    @Test
    void savingTheSameTextIsNotAnEdit() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));
        commentUpdateDto.setContent("content");

        assertNull(commentService.update(commentUpdateDto).getEditedAt());
    }

    @Test
    void newCommentIsNeverEdited() {
        commentCreateDto.setEditedAt(currentTime);

        assertNull(commentMapper.toEntity(commentCreateDto).getEditedAt());
    }

    @Test
    void nobodyHearsAboutNewCommentWithForbiddenWord() {
        when(postService.findVisiblePost(postId)).thenReturn(Optional.of(post));
        when(commentRepository.save(any(Comment.class))).thenAnswer(call -> call.getArgument(0));
        commentCreateDto.setContent("Oh shit!");

        assertTrue(commentService.create(commentCreateDto).isHidden());

        verifyNoInteractions(events, kafkaCommentEventPublisher, redisCommentEventPublisher);
    }

    @Test
    void hidesCommentAfterForbiddenWordAndAnnouncesItOnceFixed() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));
        commentUpdateDto.setContent("Oh shit!");

        assertTrue(commentService.update(commentUpdateDto).isHidden());
        verify(kafkaCommentEventPublisher).publish(
                argThat(event -> event.eventAction() == EventAction.DELETE));
        verify(events, never()).publishEvent(any(NotificationEvent.class));

        commentUpdateDto.setContent("Oh well!");
        assertFalse(commentService.update(commentUpdateDto).isHidden());
        verify(kafkaCommentEventPublisher).publish(
                argThat(event -> event.eventAction() == EventAction.CREATE));
        verify(events).publishEvent(any(NotificationEvent.class));
        verify(events, times(2)).publishEvent(new ActivityChanged(ActivityType.POST_COMMENTS, postAuthorId));
    }

    @Test
    void cannotUpdateCommentOfSomeoneElse() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));
        doThrow(new ActionNotPermittedException("no")).when(commentValidator).validateCommentAuthor(any(), eq(authorId));

        assertThrows(ActionNotPermittedException.class, () -> commentService.update(commentUpdateDto));
        assertEquals("content", comment.getContent());
        verify(commentRepository, never()).save(any());
    }

    @Test
    void authorDeletesComment() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));

        commentService.delete(commentId);

        verify(commentRepository).delete(comment);
        verify(kafkaCommentEventPublisher).publish(any(CommentPostEvent.class));
    }

    @Test
    void cannotDeleteCommentOfSomeoneElse() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));
        doThrow(new ActionNotPermittedException("no")).when(commentValidator).validateCommentAuthor(any(), eq(authorId));

        assertThrows(ActionNotPermittedException.class, () -> commentService.delete(commentId));
        verify(commentRepository, never()).delete(any());
    }

    @Test
    void cannotChangeMissingComment() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> commentService.update(commentUpdateDto));
        assertThrows(EntityNotFoundException.class, () -> commentService.delete(commentId));
    }

    @Test
    void doesNotShowCommentsOfHiddenPost() {
        when(postService.findVisiblePost(postId)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> commentService.getCommentsByPost(postId, PageRequest.of(0, 5)));
    }

    @Test
    void deleteCommentTest() {
        CommentPostEvent deleteEvent = CommentPostEvent.builder()
                .postId(postId)
                .commentDto(redisCommentMapper.toDto(comment))
                .eventAction(EventAction.DELETE)
                .build();

        when(userContext.getUserId()).thenReturn(authorId);
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));

        commentService.delete(commentId);

        verify(userContext).getUserId();
        verify(commentRepository).findById(commentId);
        verify(commentRepository).delete(comment);
        verify(kafkaCommentEventPublisher).publish(deleteEvent);
    }

    @Test
    void getCommentsByPostTest() {
        Pageable pageable = PageRequest.of(0, 5, Sort.by(Sort.Direction.ASC, "createdAt"));
        Page<Comment> page = new PageImpl<>(new ArrayList<>(List.of(comment)));
        Page<CommentDto> expected = new PageImpl<>(List.of(commentMapper.toDto(comment)));
        when(postService.findVisiblePost(postId)).thenReturn(Optional.of(post));
        when(commentRepository.findAllOnPost(eq(postId), eq(authorId), any(Pageable.class)))
                .thenReturn(page);
        when(userContext.getUserId()).thenReturn(authorId);
        Page<CommentDto> result = commentService.getCommentsByPost(postId, pageable);

        assertEquals(expected, result);
        verify(commentRepository).findAllOnPost(postId, authorId, pageable);
    }

    @Test
    void getCommentTest() {
        when(commentRepository.findById(commentId)).thenReturn(Optional.of(comment));

        Comment result = commentService.getComment(commentId);

        assertEquals(comment, result);
        verify(commentRepository).findById(commentId);
    }
}
