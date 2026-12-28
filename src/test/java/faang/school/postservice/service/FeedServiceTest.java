package faang.school.postservice.service;

import faang.school.postservice.model.PostPicture;
import faang.school.postservice.repository.PostPictureRepository;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.PostPair;
import faang.school.postservice.dto.post.RedisPostDto;
import faang.school.postservice.dto.user.UserDto;
import faang.school.postservice.mapper.redis.RedisPostMapper;
import faang.school.postservice.mapper.redis.RedisUserMapper;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.redis.RedisFeed;
import faang.school.postservice.model.redis.RedisPost;
import faang.school.postservice.repository.redis.RedisFeedRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisKeyValueTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FeedServiceTest {
    private static final int PAGE_SIZE = 2;
    private static final int CACHE_SIZE = 10;
    private static final LocalDateTime DATE = LocalDateTime.of(2026, 1, 1, 0, 0);

    private final UUID userId = UUID.randomUUID();
    private final UUID followeeId = UUID.randomUUID();

    @Mock
    private RedisFeedRepository redisFeedRepository;
    @Mock
    private PostService postService;
    @Mock
    private RedisCacheService redisCacheService;
    @Mock
    private RedisPostMapper redisPostMapper;
    @Mock
    private RedisUserMapper redisUserMapper;
    @Mock
    private UserContext userContext;
    @Mock
    private RedisKeyValueTemplate redisKeyValueTemplate;
    @Mock
    private PostPictureRepository pictureRepository;
    @InjectMocks
    private FeedService feedService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(feedService, "responseFeedSize", PAGE_SIZE);
        ReflectionTestUtils.setField(feedService, "maxFeedInRedis", CACHE_SIZE);
        when(userContext.getUserId()).thenReturn(userId);
        lenient().when(redisPostMapper.toRedisPostDto(any())).thenAnswer(call -> new RedisPostDto(
                ((RedisPost) call.getArgument(0)).getPostId(), null, null, null, null, null, null, null, null, null));
    }

    @Test
    void firstPageReturnsNewestPostsAndSavesAllIds() {
        when(redisCacheService.findUserBy(userId)).thenReturn(userFollowing(List.of(followeeId)));
        when(postService.findSortedPostsByAuthorIdsLimit(List.of(followeeId), CACHE_SIZE))
                .thenReturn(List.of(post(3), post(2), post(1)));
        when(redisCacheService.updateOrCachePost(any())).thenAnswer(call ->
                redisPost(((Post) call.getArgument(0)).getId()));

        assertEquals(List.of(3L, 2L), feedIds(null));
        assertEquals(List.of(3L, 2L, 1L), savedIds());
    }

    @Test
    void firstPageIsEmptyAfterUnfollowingEveryone() {
        when(redisCacheService.findUserBy(userId)).thenReturn(userFollowing(List.of()));

        assertTrue(feedIds(null).isEmpty());
        assertTrue(savedIds().isEmpty());
    }

    @Test
    void lastPageCanBeShorterThanPageSize() {
        LinkedHashSet<PostPair> saved = LongStream.of(3, 2, 1)
                .mapToObj(id -> new PostPair(id, DATE.plusDays(id)))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        when(redisFeedRepository.findById(userId))
                .thenReturn(Optional.of(RedisFeed.builder().userId(userId).posts(saved).build()));
        when(postService.keepVisibleToEveryone(anyList())).thenAnswer(call -> call.getArgument(0));
        when(postService.findRedisPostAndCacheIfNotExist(anyLong())).thenAnswer(call -> redisPost(call.getArgument(0)));

        assertEquals(List.of(1L), feedIds(2L));

        // Post 2 was hidden after the feed was saved
        when(postService.keepVisibleToEveryone(List.of(2L, 1L))).thenReturn(List.of(1L));
        assertEquals(List.of(1L), feedIds(3L));
    }

    @Test
    void showsPicturesInTheOrderTheyWereAdded() {
        UUID first = new UUID(9L, 1L);
        UUID second = new UUID(1L, 2L);
        when(redisFeedRepository.findById(userId)).thenReturn(Optional.of(RedisFeed.builder().userId(userId)
                .posts(new LinkedHashSet<>(List.of(new PostPair(3L, DATE), new PostPair(2L, DATE), new PostPair(1L, DATE))))
                .build()));
        when(postService.keepVisibleToEveryone(anyList())).thenAnswer(call -> call.getArgument(0));
        when(postService.findRedisPostAndCacheIfNotExist(anyLong())).thenAnswer(call -> redisPost(call.getArgument(0)));
        when(pictureRepository.findAllByPostIdInOrderByPlace(List.of(2L, 1L)))
                .thenReturn(List.of(new PostPicture(first, 1), new PostPicture(second, 1)));

        List<RedisPostDto> posts = feedService.getUserFeedBy(3L).getDtos();

        assertEquals(List.of(List.of(), List.of(first, second)),
                posts.stream().map(RedisPostDto::getPictureIds).toList());
    }

    private List<Long> feedIds(Long afterPostId) {
        return feedService.getUserFeedBy(afterPostId).getDtos().stream().map(RedisPostDto::getId).toList();
    }

    private List<Long> savedIds() {
        ArgumentCaptor<RedisFeed> feed = ArgumentCaptor.forClass(RedisFeed.class);
        verify(redisFeedRepository).save(feed.capture());
        return feed.getValue().getPosts().stream().map(PostPair::postId).toList();
    }

    private UserDto userFollowing(List<UUID> followeeIds) {
        UserDto user = new UserDto();
        user.setId(userId);
        user.setFolloweeIds(followeeIds);
        return user;
    }

    private Post post(long id) {
        return Post.builder().id(id).authorId(followeeId).publishedAt(DATE.plusDays(id)).build();
    }

    private RedisPost redisPost(long id) {
        return RedisPost.builder().postId(id).authorId(followeeId).publishedAt(DATE.plusDays(id)).build();
    }
}
