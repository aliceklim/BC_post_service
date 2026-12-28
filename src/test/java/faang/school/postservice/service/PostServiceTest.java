package faang.school.postservice.service;

import java.util.Set;
import faang.school.postservice.service.moderation.ModerationDictionary;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.post.PostDto;
import faang.school.postservice.dto.user.UserDto;
import faang.school.postservice.exception.ActionNotPermittedException;
import faang.school.postservice.exception.AlreadyDeletedException;
import faang.school.postservice.exception.AlreadyPostedException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.mapper.PostMapperImpl;
import faang.school.postservice.messaging.achievement.ActivityChanged;
import faang.school.postservice.messaging.achievement.ActivityType;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.redis.RedisPost;
import faang.school.postservice.repository.PostRepository;
import faang.school.postservice.validator.PostValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.Assert.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PostServiceTest {
    @Mock
    private PublisherService publisherService;
    @Mock
    private ThreadPoolTaskExecutor postEventTaskExecutor;
    @Mock
    private RedisCacheService redisCacheService;
    @Mock
    private PostRepository postRepository;
    @Spy
    private PostMapperImpl postMapper;
    @Mock
    private PostValidator postValidator;
    @Mock
    private ApplicationEventPublisher events;
    @Spy
    private ModerationDictionary moderationDictionary = new ModerationDictionary();
    @Spy
    private UserContext userContext = new UserContext();
    @InjectMocks
    private PostService postService;
    private PostDto publishPostDto;
    private PostDto updatePostDto;
    private Post post;
    private Post secondPost;
    private List<Post> twoPostsList;
    private RedisPost redisPost;
    private UserDto userDto;
    private LocalDateTime currentTime;
    private LocalDateTime scheduledAt;
    private LocalDateTime updatedScheduledAt;
    private final UUID authorId = new UUID(0L, 1L);
    private final Long projectId = 1L;
    private final Long postId = 1L;
    private final Long secondPostId = 2L;
    private final UUID firstFollowerId = new UUID(0L, 10L);
    private final UUID secondFollowerId = new UUID(0L, 20L);
    private final String content = "Content";
    private final String updatedContent = "UpdatedContent";

    @BeforeEach
    void setUp() {
        moderationDictionary.setObsceneWordsDictionary(Set.of("shit"));
        userContext.setUserId(new UUID(0L, 30L));
        ReflectionTestUtils.setField(postService, "sublistSize", 100);
        ReflectionTestUtils.setField(postService, "batchSize", 1000);
        currentTime = LocalDateTime.now();
        scheduledAt = LocalDateTime.now().plusDays(1);
        updatedScheduledAt = LocalDateTime.now().plusDays(2);
        publishPostDto = PostDto.builder()
                .content(content)
                .authorId(authorId)
                .build();
        updatePostDto = PostDto.builder()
                .id(postId)
                .content(updatedContent)
                .scheduledAt(updatedScheduledAt)
                .build();
        post = Post.builder()
                .id(postId)
                .projectId(projectId)
                .content(content)
                .authorId(authorId)
                .published(false)
                .deleted(false)
                .scheduledAt(scheduledAt)
                .createdAt(currentTime)
                .verified(true)
                .build();
        secondPost = Post.builder()
                .id(secondPostId)
                .projectId(projectId)
                .content(updatedContent)
                .authorId(authorId)
                .published(true)
                .deleted(true)
                .scheduledAt(updatedScheduledAt)
                .createdAt(currentTime)
                .verified(true)
                .build();
        twoPostsList = new ArrayList<>(List.of(post, secondPost));
        redisPost = RedisPost.builder()
                .postId(postId)
                .content(content)
                .authorId(authorId)
                .version(1)
                .build();
        userDto = UserDto.builder()
                .id(authorId)
                .followerIds(List.of(firstFollowerId, secondFollowerId))
                .build();

    }

    @Test
    void cratePostTest() {
        when(postRepository.save(any(Post.class))).thenReturn(post);

        PostDto result = postService.crateDraftPost(publishPostDto);

        assertEquals(postMapper.toDto(post), result);
        verify(postValidator).validateData(publishPostDto);
    }

    @Test
    void newDraftCannotOverwriteOrPublishPost() {
        when(postRepository.save(any(Post.class))).thenAnswer(call -> call.getArgument(0));

        PostDto result = postService.crateDraftPost(PostDto.builder().id(7L).content(content).authorId(authorId)
                .published(true).commentsId(List.of(5L)).likesId(List.of(6L)).build());

        assertEquals(0L, result.getId());
        assertFalse(result.isPublished());
        assertEquals(List.of(), result.getCommentsId());
        assertEquals(List.of(), result.getLikesId());
    }

    @Test
    void doesNotShowDraftsOfSomeoneElse() {
        doThrow(new ActionNotPermittedException("no")).when(postValidator).validateCurrentUserIs(authorId);

        assertThrows(ActionNotPermittedException.class, () -> postService.getUserDrafts(authorId));
        verifyNoInteractions(postRepository);
    }

    @Test
    void publishPostTest() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(redisCacheService.findUserBy(authorId)).thenReturn(userDto);
        when(redisCacheService.mapPostToRedisPostAndSetDefaultVersion(any(Post.class))).thenReturn(redisPost);

        PostDto result = postService.publishPost(postId);

        assertTrue(result.isPublished());
        verify(postRepository).findById(postId);
        verify(publisherService).publishPostEventToRedis(any(Post.class));
        verify(redisCacheService).findUserBy(authorId);
        verify(redisCacheService).updateOrCacheUser(userDto);
        verify(redisCacheService).mapPostToRedisPostAndSetDefaultVersion(any(Post.class));
        verify(redisCacheService).saveRedisPost(redisPost);
        verify(postEventTaskExecutor).execute(any(Runnable.class));
        verify(events).publishEvent(new ActivityChanged(ActivityType.POSTS_PUBLISHED, authorId));
    }

    @Test
    void updatePostTest() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        PostDto expected = postMapper.toDto(post);
        expected.setContent(updatedContent);

        PostDto result = postService.updatePost(updatePostDto);

        assertEquals(updatedContent, result.getContent());
        verify(postRepository).findById(postId);
        verify(postValidator).validateAuthorUpdate(post, updatePostDto);
    }

    @Test
    void softDeleteTest() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(redisCacheService.findUserBy(authorId)).thenReturn(userDto);

        PostDto result = postService.softDeletePost(postId);

        assertTrue(result.isDeleted());
        verify(redisCacheService).findUserBy(authorId);
        verify(redisCacheService).updateOrCacheUser(userDto);
        verify(postEventTaskExecutor).execute(any(Runnable.class));
        for (ActivityType type : ActivityType.values()) {
            verify(events).publishEvent(new ActivityChanged(type, authorId));
        }
    }

    @Test
    void getPostTest() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        post.setPublished(true);

        PostDto result = postService.getPostById(postId);

        assertEquals(postMapper.toDto(post), result);
        verify(postRepository).findById(postId);
        verify(publisherService).publishPostEventToRedis(post);
        verify(postEventTaskExecutor).execute(any(Runnable.class));
    }

    @Test
    void getUserDraftsTest() {
        when(postRepository.findByAuthorId(authorId)).thenReturn(twoPostsList);

        List<PostDto> result = postService.getUserDrafts(authorId);

        assertEquals(1, result.size());
        assertEquals(postMapper.toDto(post), result.get(0));
        verify(postRepository).findByAuthorId(authorId);
        verify(postValidator).validateUserId(authorId);
    }

    @Test
    void getProjectDraftsTest() {
        when(postRepository.findByProjectId(1L)).thenReturn(twoPostsList);
        secondPost.setPublished(false);
        secondPost.setDeleted(false);
        PostDto firstExpected = postMapper.toDto(post);
        PostDto secondExpected = postMapper.toDto(secondPost);

        List<PostDto> result = postService.getProjectDrafts(1L);

        assertEquals(2, result.size());
        assertEquals(secondExpected, result.get(1));
        assertEquals(List.of(firstExpected, secondExpected), result);
        verify(postRepository).findByProjectId(1L);
        verify(postValidator).validateProjectId(1L);
    }

    @Test
    void getAllPostsByAuthorIdTest() {
        when(postRepository.findByAuthorIdWithLikes(authorId)).thenReturn(twoPostsList);

        List<PostDto> result = postService.getAllPostsByAuthorId(authorId);

        assertEquals(2, result.size());
        assertEquals(postMapper.toDto(post), result.get(0));
        verify(postValidator).validateUserId(authorId);
        verify(postRepository).findByAuthorIdWithLikes(authorId);
        verify(publisherService).publishPostEventToRedis(post);
        verify(postEventTaskExecutor).execute(any(Runnable.class));
    }

    @Test
    void getAllPostsByAuthorIdAndPublishedTest(){
        secondPost.setDeleted(false);
        when(postRepository.findByAuthorId(authorId)).thenReturn(twoPostsList);

        List<PostDto> result = postService.getAllPostsByAuthorIdAndPublished(authorId);

        assertEquals(1, result.size());
        assertEquals(postMapper.toDto(secondPost), result.get(0));
    }

    @Test
    void getProjectPostsTest() {
        lenient().when(postRepository.findByProjectId(1L)).thenReturn(twoPostsList);
        secondPost.setPublished(false);
        secondPost.setDeleted(false);
        PostDto firstExpected = postMapper.toDto(post);
        PostDto secondExpected = postMapper.toDto(secondPost);

        List<PostDto> result = postService.getAllPostsByProjectId(1L);

        assertEquals(2, result.size());
        assertEquals(secondExpected, result.get(1));
        assertEquals(List.of(firstExpected, secondExpected), result);
        verify(postValidator).validateProjectId(1L);
        verify(postRepository).findByProjectId(1L);
        verify(publisherService, times(2)).publishPostEventToRedis(any(Post.class));
    }

    @Test
    void findByPostTest() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));

        Post result = postService.findPostBy(postId);

        assertEquals(post, result);
    }

    @Test
    void getPostByIdDataValidationExceptionTest() {
        when(postRepository.findById(1L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> postService.getPostById(1L));
    }

    @Test
    void createPostDataValidationExceptionTest() {
        when(postRepository.findById(secondPostId)).thenReturn(Optional.of(secondPost));

        assertThrows(AlreadyPostedException.class, () -> postService.publishPost(secondPostId));
    }

    @Test
    void softDeletePostExceptionTest() {
        when(postRepository.findById(secondPostId)).thenReturn(Optional.of(secondPost));

        assertThrows(AlreadyDeletedException.class, () -> postService.softDeletePost(secondPostId));
    }

    @Test
    void getPostByIdExceptionTest() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));

        assertThrows(EntityNotFoundException.class, () -> postService.getPostById(postId));
    }

    @Test
    void onlyAuthorCanChangePostTest() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        doThrow(new ActionNotPermittedException("Only author can perform this action"))
                .when(postValidator).validateCurrentUserIsAuthor(post);

        assertThrows(ActionNotPermittedException.class, () -> postService.updatePost(updatePostDto));
        assertThrows(ActionNotPermittedException.class, () -> postService.publishPost(postId));
        assertThrows(ActionNotPermittedException.class, () -> postService.softDeletePost(postId));

        assertEquals(content, post.getContent());
        assertFalse(post.isPublished());
        assertFalse(post.isDeleted());
    }

    @Test
    void onlyAuthorSeesPostWithForbiddenWord() {
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(postRepository.findByAuthorId(authorId)).thenReturn(List.of(post));
        post.setPublished(true);
        post.setVerified(false);

        assertThrows(EntityNotFoundException.class, () -> postService.getPostById(postId));
        assertTrue(postService.findVisiblePost(postId).isEmpty());
        assertEquals(List.of(), postService.getAllPostsByAuthorIdAndPublished(authorId));

        userContext.setUserId(authorId);
        assertTrue(postService.getPostById(postId).isHidden());
        assertTrue(postService.findVisiblePost(postId).isPresent());
        assertEquals(1, postService.getAllPostsByAuthorIdAndPublished(authorId).size());
    }

    @Test
    void postWithForbiddenWordIsNotAddedToFeeds() {
        post.setContent("Oh shit!");
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));

        PostDto result = postService.publishPost(postId);

        assertTrue(result.isPublished());
        assertTrue(result.isHidden());
        verifyNoInteractions(redisCacheService, publisherService, postEventTaskExecutor);
    }

    @Test
    void editingHidesAndShowsPost() {
        post.setPublished(true);
        when(postRepository.findById(postId)).thenReturn(Optional.of(post));
        when(redisCacheService.findUserBy(authorId)).thenReturn(userDto);

        updatePostDto.setContent("Oh shit!");
        assertTrue(postService.updatePost(updatePostDto).isHidden());
        verify(redisCacheService, never()).updateOrCachePost(post);

        updatePostDto.setContent("Oh well!");
        assertFalse(postService.updatePost(updatePostDto).isHidden());
        verify(redisCacheService).updateOrCachePost(post);
        for (ActivityType type : ActivityType.values()) {
            verify(events, times(2)).publishEvent(new ActivityChanged(type, authorId));
        }
    }
}
