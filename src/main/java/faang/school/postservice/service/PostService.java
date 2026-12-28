package faang.school.postservice.service;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.corrector.TextGearsAPIService;
import faang.school.postservice.dto.PostPair;
import faang.school.postservice.dto.corrector.TextGearsResponse;
import faang.school.postservice.dto.kafka.EventAction;
import faang.school.postservice.dto.kafka.PostEvent;
import com.google.common.collect.Lists;
import faang.school.postservice.dto.post.PostDto;
import faang.school.postservice.dto.post.PostViewEvent;
import faang.school.postservice.dto.user.UserDto;
import faang.school.postservice.exception.*;
import faang.school.postservice.mapper.PostMapper;
import faang.school.postservice.messaging.achievement.ActivityChanged;
import faang.school.postservice.messaging.achievement.ActivityType;
import faang.school.postservice.messaging.publisher.KafkaPostProducer;
import faang.school.postservice.messaging.publisher.KafkaPostViewProducer;
import faang.school.postservice.model.redis.RedisPost;
import faang.school.postservice.model.Post;
import faang.school.postservice.repository.PostRepository;
import faang.school.postservice.service.moderation.ModerationDictionary;
import faang.school.postservice.validator.PostValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
@Slf4j
public class PostService {
    private final PostMapper postMapper;
    private final PostValidator postValidator;
    private final PostRepository postRepository;
    private final PublisherService publisherService;
    private final RedisCacheService redisCacheService;
    private final KafkaPostProducer kafkaPostProducer;
    private final KafkaPostViewProducer kafkaPostViewProducer;
    private final Executor threadPoolForPostModeration;
    private final ThreadPoolTaskExecutor threadPoolTaskExecutor;
    private final ModerationDictionary moderationDictionary;
    private final TextGearsAPIService textGearsAPIService;
    private final ApplicationEventPublisher events;
    private final UserContext userContext;

    @Value("${post.moderation.scheduler.sublist-size}")
    private int sublistSize;
    @Value("${spring.data.kafka.util.batch-size}")
    private int batchSize;

    @Transactional
    public PostDto crateDraftPost(PostDto postDto) {
        postValidator.validateData(postDto);

        // Take only what the author may choose. With the sent ID, save() would overwrite an existing post.
        PostDto draft = PostDto.builder()
                .content(postDto.getContent())
                .authorId(postDto.getAuthorId())
                .projectId(postDto.getProjectId())
                .scheduledAt(postDto.getScheduledAt())
                .build();
        Post post = postMapper.toEntity(draft);
        checkWords(post);
        Post savedPost = postRepository.save(post);
        log.info("Draft post was created successfully, draftId={}", savedPost.getId());
        return postMapper.toDto(savedPost);
    }

    @Transactional
    public PostDto publishPost(long postId) {
        Post post = findPostBy(postId);
        postValidator.validateCurrentUserIsAuthor(post);

        if (post.isPublished() || (post.getScheduledAt() != null
                && post.getScheduledAt().isBefore(LocalDateTime.now()))) {
            throw new AlreadyPostedException("You can't publish post, that has been published");
        }
        if (post.isDeleted()) {
            throw new AlreadyDeletedException(("You can't publish post, that has been deleted"));
        }

        post.setPublished(true);
        post.setPublishedAt(LocalDateTime.now());
        checkWords(post);
        log.info("PostId={} was published successfully", post.getId());

        if (!post.isHidden()) {
            publisherService.publishPostEventToRedis(post);
            savePostAndAuthorToRedisAndSendEventToKafka(post);
        }
        events.publishEvent(new ActivityChanged(ActivityType.POSTS_PUBLISHED, post.getAuthorId()));
        return postMapper.toDto(post);
    }

    @Transactional
    public PostDto updatePost(PostDto updatePost) {
        long postId = updatePost.getId();
        Post post = findPostBy(postId);
        postValidator.validateCurrentUserIsAuthor(post);
        postValidator.validateAuthorUpdate(post, updatePost);
        LocalDateTime updateScheduleAt = updatePost.getScheduledAt();

        if (updateScheduleAt != null && updateScheduleAt.isAfter(post.getScheduledAt())) {
            post.setScheduledAt(updateScheduleAt);
        }

        boolean wasHidden = post.isHidden();
        post.setContent(updatePost.getContent());
        checkWords(post);
        post.setUpdatedAt(LocalDateTime.now());
        log.info("PostID: {} has been successfully updated ", postId);

        if (post.isDeleted()) {
            publishPostDeleteEventToKafka(post);
        } else if (post.isPublished() && post.isHidden() != wasHidden) {
            if (post.isHidden()) {
                publishPostDeleteEventToKafka(post);
            } else {
                addToFeeds(post);
            }
            publishAllActivityChanged(post);
        } else if (post.isPublished() && !post.isHidden()) {
            PostPair postPair = buildPostPair(postId, null);
            PostEvent event = buildPostEvent(Collections.emptyList(), postPair, EventAction.UPDATE);

            UserDto userDto = redisCacheService.findUserBy(post.getAuthorId());
            redisCacheService.updateOrCacheUser(userDto);

            kafkaPostProducer.publish(event);
        }

        return postMapper.toDto(post);
    }

    @Transactional
    public PostDto softDeletePost(Long postId) {
        Post post = findPostBy(postId);
        postValidator.validateCurrentUserIsAuthor(post);
        if (post.isDeleted()) {
            throw new AlreadyDeletedException(String.format("PostID: %d has been already deleted", postId));
        }

        post.setDeleted(true);
        postRepository.save(post);
        log.info("PostId={} was soft-deleted successfully", postId);

        publishPostDeleteEventToKafka(post);
        // Its likes and comments don't count any more either
        publishAllActivityChanged(post);

        return postMapper.toDto(post);
    }

    @Transactional(readOnly = true)
    public PostDto getPostById(Long postId) {
        Post post = findPostBy(postId);

        // Same answer as for a post that doesn't exist, so nobody can find out about drafts and hidden posts
        if (!post.isVisibleTo(userContext.getUserId())) {
            throw new EntityNotFoundException(String.format("PostID: %d, doesn't exist", postId));
        }

        publisherService.publishPostEventToRedis(post);
        publishPostViewEventToKafka(List.of(postId));

        return postMapper.toDto(post);
    }

    public List<PostDto> getUserDrafts(UUID userId) {
        postValidator.validateCurrentUserIs(userId);
        postValidator.validateUserId(userId);

        List<PostDto> userDrafts = postRepository.findByAuthorId(userId).stream()
                .filter(post -> !post.isPublished() && !post.isDeleted())
                .sorted((p1, p2) -> p2.getCreatedAt().compareTo(p1.getCreatedAt()))
                .map(postMapper::toDto)
                .toList();

        log.info("UserId={} drafts have been taken from DB", userId);
        return userDrafts;
    }

    public List<PostDto> getProjectDrafts(Long projectId) {
        postValidator.validateProjectId(projectId);

        List<PostDto> projectDrafts = postRepository.findByProjectId(projectId).stream()
                .filter(post -> !post.isPublished() && !post.isDeleted())
                .sorted((p1, p2) -> p2.getCreatedAt().compareTo(p1.getCreatedAt()))
                .map(postMapper::toDto)
                .toList();

        log.info("Drafts for projectId={} have been taken from DB", projectId);
        return projectDrafts;
    }

    @Transactional(readOnly = true)
    public List<PostDto> getAllPostsByAuthorId(UUID authorId) {
        postValidator.validateUserId(authorId);

        List<Post> userPosts = postRepository.findByAuthorIdWithLikes(authorId).stream()
                .sorted((p1, p2) -> p2.getCreatedAt().compareTo(p1.getCreatedAt()))
                .peek(publisherService::publishPostEventToRedis)
                .toList();

        List<Long> postIds = getPostIds(userPosts);

        publishPostViewEventToKafka(postIds);

        return userPosts.stream()
                .map(postMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PostDto> getAllPostsByProjectId(Long projectId) {
        postValidator.validateProjectId(projectId);

        List<Post> userPosts = postRepository.findByProjectId(projectId).stream()
                .filter(post -> !post.isDeleted() && !post.isPublished())
                .sorted(Comparator.comparing(Post::getCreatedAt).reversed())
                .peek(publisherService::publishPostEventToRedis)
                .toList();

        List<Long> postIds = getPostIds(userPosts);

        publishPostViewEventToKafka(postIds);

        return userPosts.stream()
                .map(postMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PostDto> getAllPostsByAuthorIdAndPublished(UUID authorId) {
        List<Post> userPosts = postRepository.findByAuthorId(authorId).stream()
                .filter(post -> post.isVisibleTo(userContext.getUserId()))
                .sorted(Comparator.comparing(Post::getCreatedAt).reversed())
                .peek(publisherService::publishPostEventToRedis)
                .toList();

        List<Long> postIds = getPostIds(userPosts);

        publishPostViewEventToKafka(postIds);

        return userPosts.stream()
                .map(postMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PostDto> getAllPostsByProjectIdAndPublished(Long projectId) {
        List<Post> userPosts = postRepository.findByProjectId(projectId).stream()
                .filter(post -> post.isVisibleTo(userContext.getUserId()))
                .sorted(Comparator.comparing(Post::getCreatedAt).reversed())
                .peek(publisherService::publishPostEventToRedis)
                .toList();

        List<Long> postIds = getPostIds(userPosts);

        publishPostViewEventToKafka(postIds);

        return userPosts.stream()
                .map(postMapper::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<PostDto> getAllPostsByHashtagId(String content, Pageable pageable) {
        return postRepository.findByHashtagsContent(content, pageable)
                .map(post -> {
                    publisherService.publishPostEventToRedis(post);
                    publishPostViewEventToKafka(List.of(post.getId()));
                    return postMapper.toDto(post);
                });
    }

    @Transactional(readOnly = true)
    public Post getPostByIdInternal(Long id) {
        return postRepository.findById(id)
                .orElseThrow(() -> new DataValidationException("'Post not in database' error occurred while fetching post"));
    }

    @Transactional
    public Post updatePostInternal(Post post) {
        return postRepository.save(post);
    }

    public void doPostModeration() {
        log.info("Post moderation started");
        List<Post> notVerifiedPost = postRepository.findNotVerified();
        List<List<Post>> partitionList = new ArrayList<>();

        if (notVerifiedPost.size() > sublistSize) {
            partitionList = Lists.partition(notVerifiedPost, sublistSize);
        } else {
            partitionList.add(notVerifiedPost);
        }

        partitionList.forEach(list -> threadPoolForPostModeration.execute(() -> checkListForObsceneWords(list)));
        log.info("All posts have been moderated");
    }

    private void publishPostDeleteEventToKafka(Post post) {
        long postId = post.getId();
        UUID authorId = post.getAuthorId();

        UserDto userDto = redisCacheService.findUserBy(authorId);
        redisCacheService.updateOrCacheUser(userDto);

        List<UUID> followerIds = userDto.getFollowerIds();
        PostPair postPair = buildPostPair(postId, post.getPublishedAt());

        if (followerIds != null && !followerIds.isEmpty()) {
            log.info("Author of Post with ID: {} has {} amount of followeers", authorId, followerIds.size());

            publishPostPublishOrDeleteEventToKafka(followerIds, postPair, EventAction.DELETE);
        } else {
            log.warn("Author of Post with ID: {} does not have any followers", authorId);

            PostEvent event = buildPostEvent(Collections.emptyList(), postPair, EventAction.DELETE);
            kafkaPostProducer.publish(event);
        }
    }

    public void publishPostViewEventToKafka(List<Long> postIds) {
        threadPoolTaskExecutor.execute(() -> {
            postIds.forEach(postId -> {
                PostViewEvent event = buildPostViewEvent(postId);

                kafkaPostViewProducer.publish(event);
            });
        });
    }

    private void savePostAndAuthorToRedisAndSendEventToKafka(Post post) {
        long postId = post.getId();
        UUID authorId = post.getAuthorId();

        UserDto userDto = redisCacheService.findUserBy(authorId);
        redisCacheService.updateOrCacheUser(userDto);

        RedisPost redisPost = redisCacheService.mapPostToRedisPostAndSetDefaultVersion(post);
        redisCacheService.saveRedisPost(redisPost);

        List<UUID> followerIds = userDto.getFollowerIds();
        PostPair postPair = buildPostPair(postId, post.getPublishedAt());

        publishPostPublishOrDeleteEventToKafka(followerIds, postPair, EventAction.CREATE);
    }

    private void publishPostPublishOrDeleteEventToKafka(List<UUID> followersIds, PostPair postPair, EventAction eventAction) {
        threadPoolTaskExecutor.execute(() -> {
            for (int i = 0; i < followersIds.size(); i += batchSize) {
                int endIndex = Math.min(i + batchSize, followersIds.size());
                List<UUID> sublist = followersIds.subList(i, endIndex);

                PostEvent event = buildPostEvent(sublist, postPair, eventAction);

                kafkaPostProducer.publish(event);
            }
        });
    }

    @Transactional
    public Post findPostBy(long postId) {
        return postRepository.findById(postId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("PostID: %d, doesn't exist", postId)));
    }

    /** Also finds hidden posts of others, so use findVisiblePost for everything that users ask for. */
    @Transactional
    public Optional<Post> findAlreadyPublishedAndNotDeletedPost(long postId) {
        return postRepository.findPublishedAndNotDeletedBy(postId);

    }

    /** Finds published posts that the logged-in user may see. */
    public Optional<Post> findVisiblePost(long postId) {
        return postRepository.findById(postId).filter(post -> post.isVisibleTo(userContext.getUserId()));
    }

    /** Keeps the order. */
    public List<Long> keepVisibleToEveryone(List<Long> postIds) {
        Set<Long> visibleIds = postRepository.findIdsVisibleToEveryone(postIds);
        return postIds.stream().filter(visibleIds::contains).toList();
    }

    private PostPair buildPostPair(long postId, LocalDateTime publishedAt) {
        return PostPair.builder()
                .postId(postId)
                .publishedAt(publishedAt)
                .build();
    }

    private PostEvent buildPostEvent(List<UUID> followerIds, PostPair postPair, EventAction eventAction) {
        return PostEvent.builder()
                .postPair(postPair)
                .followersIds(followerIds)
                .eventAction(eventAction)
                .build();
    }

    private PostViewEvent buildPostViewEvent(long postId) {
        return PostViewEvent.builder()
                .postId(postId)
                .build();
    }

    private List<Long> getPostIds(List<Post> posts) {
        return posts.stream().map(Post::getId).toList();
    }

    private void checkListForObsceneWords(List<Post> posts) {
        posts.forEach(post -> {
            checkWords(post);
            log.info("PostId={} has been checked for obscene words", post.getId());
        });

        postRepository.saveAll(posts);
    }

    private void checkWords(Post post) {
        post.setChecked(!moderationDictionary.checkWordContent(post.getContent()));
    }

    private void addToFeeds(Post post) {
        redisCacheService.updateOrCachePost(post);
        List<UUID> followerIds = redisCacheService.findUserBy(post.getAuthorId()).getFollowerIds();
        if (followerIds != null) {
            publishPostPublishOrDeleteEventToKafka(followerIds, buildPostPair(post.getId(), post.getPublishedAt()),
                    EventAction.CREATE);
        }
    }

    private void publishAllActivityChanged(Post post) {
        for (ActivityType type : ActivityType.values()) {
            events.publishEvent(new ActivityChanged(type, post.getAuthorId()));
        }
    }

    public void incrementPostViewByPostId(long postId) {
        postRepository.incrementPostViewByPostId(postId);
    }

    @Transactional
    public RedisPost findRedisPostAndCacheIfNotExist(long postId) {
        return redisCacheService.findRedisPostBy(postId)
                .orElseGet(() -> findPostByIdAndCacheHim(postId));
    }

    private RedisPost findPostByIdAndCacheHim(long postId) {
        log.warn("PostID {} was not found in Redis. Retrieving from the database and caching in Redis.", postId);

        Post post = findAlreadyPublishedAndNotDeletedPost(postId)
                .orElseThrow(() -> new EntityNotFoundException(String.format(
                        "Post with ID: %d not published yet or already deleted", postId)));
        return redisCacheService.cachePost(post);
    }

    @Transactional
    public List<Post> findSortedPostsByAuthorIdsLimit(List<UUID> authorIds, long requiredAmount) {
        return postRepository.findSortedPostsByAuthorIdsAndLimit(authorIds, requiredAmount);
    }

    @Transactional
    public List<Post> findSortedPostsFromPostDateAndAuthorsLimit(List<UUID> followees, LocalDateTime lastPostDate,
                                                                 int limit) {
        return postRepository.findSortedPostsFromPostDateAndAuthorsLimit(followees, lastPostDate, limit);
    }
    @Transactional
    public void processSpellCheckUnpublishedPosts() {
        List<Post> unpublishedPosts = postRepository.findNotPublishedAndNotDeleted();
        log.info("Posts to be corrected: {}", unpublishedPosts.size());
        unpublishedPosts.forEach(post -> {
            String correctedText = textGearsAPIService.correctText(post.getContent());
            log.info("Initial text: {}, corrected text:{}", post.getContent(), correctedText);
            post.setContent(correctedText);
            postRepository.save(post);
        });
    }
}