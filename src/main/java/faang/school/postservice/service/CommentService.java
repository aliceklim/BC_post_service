package faang.school.postservice.service;

import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.comment.CommentCountDto;
import faang.school.postservice.dto.comment.CommentDto;
import faang.school.postservice.dto.kafka.CommentPostEvent;
import faang.school.postservice.dto.kafka.EventAction;
import faang.school.postservice.dto.redis.CommentEventDto;
import faang.school.postservice.mapper.CommentMapper;
import faang.school.postservice.mapper.redis.RedisCommentMapper;
import faang.school.postservice.messaging.achievement.ActivityChanged;
import faang.school.postservice.messaging.achievement.ActivityType;
import faang.school.postservice.model.Comment;
import faang.school.postservice.model.Post;
import faang.school.postservice.messaging.notification.NotificationEvent;
import faang.school.postservice.messaging.publisher.KafkaCommentProducer;
import faang.school.postservice.repository.CommentRepository;
import faang.school.postservice.service.moderation.ModerationDictionary;
import faang.school.postservice.service.redis.CommentEventPublisher;
import faang.school.postservice.validator.CommentValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class CommentService {
    private static final int MAX_IDS = 100;

    private final UserContext userContext;
    private final CommentRepository commentRepository;
    private final CommentMapper commentMapper;
    private final PostService postService;
    private final CommentValidator commentValidator;
    private final RedisCacheService redisCacheService;
    private final CommentEventPublisher redisCommentEventPublisher;
    private final RedisCommentMapper redisCommentMapper;
    private final KafkaCommentProducer kafkaCommentEventPublisher;
    private final ApplicationEventPublisher events;
    private final ModerationDictionary moderationDictionary;

    @Transactional
    public CommentDto create(CommentDto commentDto){
        Post post = postService.findVisiblePost(commentDto.getPostId())
                .orElseThrow(() ->
                        new EntityNotFoundException(String.format("PostID %d not published yet or already deleted",
                                commentDto.getPostId())));
        Comment comment = commentMapper.toEntity(commentDto);
        comment.setPost(post);
        checkWords(comment);
        Comment entity = commentRepository.save(comment);
        log.info("CommentId {} created and saved", entity.getId());

        if (!entity.isHidden()) {
            announce(entity);
        }

        redisCacheService.updateOrCacheUser(redisCacheService.findUserBy(comment.getAuthorId()));

        return commentMapper.toDto(entity);
    }

    @Transactional
    public CommentDto update(CommentDto commentDto){

        Comment comment = getComment(commentDto.getId());
        commentValidator.validateCommentAuthor(userContext.getUserId(), comment.getAuthorId());
        if (!comment.getContent().equals(commentDto.getContent())) {
            comment.setEditedAt(LocalDateTime.now());
        }
        boolean wasHidden = comment.isHidden();
        comment.setContent(commentDto.getContent());
        checkWords(comment);
        comment.setUpdatedAt(LocalDateTime.now());
        commentRepository.save(comment);
        log.info("CommentID {} is updated", comment.getId());

        if (comment.isHidden()) {
            // The feed keeps a few comments of each post
            publishKafkaCommentEvent(comment, EventAction.DELETE);
            events.publishEvent(new ActivityChanged(ActivityType.POST_COMMENTS, comment.getPost().getAuthorId()));
        } else if (wasHidden) {
            announce(comment);
        } else {
            publishKafkaCommentEvent(comment, EventAction.UPDATE);
        }

        return commentMapper.toDto(comment);
    }

    @Transactional
    public void delete(Long commentId){
        Comment comment = getComment(commentId);
        commentValidator.validateCommentAuthor(userContext.getUserId(), comment.getAuthorId());
        commentValidator.validateUserExist(comment.getAuthorId());
        log.info("CommentID {} is deleted", comment.getId());

        publishKafkaCommentEvent(comment, EventAction.DELETE);

        commentRepository.delete(comment);
        events.publishEvent(new ActivityChanged(ActivityType.POST_COMMENTS, comment.getPost().getAuthorId()));
    }

    public Page<CommentDto> getCommentsByPost(Long postId, Pageable pageable) {
        if (postService.findVisiblePost(postId).isEmpty()) {
            throw new EntityNotFoundException(
                    String.format("PostID %d not published yet or already deleted", postId));
        }
        pageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Order.asc("createdAt")));
        Page<Comment> comments = commentRepository.findAllOnPost(postId, userContext.getUserId(), pageable);
        List<CommentDto> dtos = comments.stream()
                .map(commentMapper::toDto)
                .toList();

        return new PageImpl<>(dtos);
    }

    /** Posts without comments, hidden or unknown, all get the same answer: 0. */
    @Transactional(readOnly = true)
    public List<CommentCountDto> getCounts(List<Long> postIds) {
        if (postIds.isEmpty() || postIds.size() > MAX_IDS) {
            throw new DataValidationException(String.format("Ask for 1 to %d IDs at a time", MAX_IDS));
        }
        Map<Long, Long> counts = commentRepository.countOnPosts(postIds).stream()
                .collect(Collectors.toMap(CommentCountDto::postId, CommentCountDto::count));
        return postIds.stream().distinct()
                .map(postId -> new CommentCountDto(postId, counts.getOrDefault(postId, 0L)))
                .toList();
    }

    private void checkWords(Comment comment) {
        comment.setChecked(!moderationDictionary.checkWordContent(comment.getContent()));
    }

    /** Tells everyone who needs to know about a comment that just became visible. */
    private void announce(Comment comment) {
        publishCommentCreationEvent(comment);
        publishKafkaCommentEvent(comment, EventAction.CREATE);
        events.publishEvent(NotificationEvent.postCommented(comment));
        events.publishEvent(new ActivityChanged(ActivityType.POST_COMMENTS, comment.getPost().getAuthorId()));
    }

    private void publishCommentCreationEvent(Comment comment) {
        long commentId = comment.getId();
        UUID authorId = comment.getAuthorId();
        long postId = comment.getPost().getId();

        CommentEventDto commentEventDto = CommentEventDto.builder()
                .commentId(commentId)
                .authorId(authorId)
                .postId(postId)
                .createdAt(comment.getCreatedAt())
                .build();
        redisCommentEventPublisher.publish(commentEventDto);
        log.info("Comment creation event published: commentID {}, authorID {}, postID {}", commentId, authorId, postId);
    }

    private void publishKafkaCommentEvent(Comment comment, EventAction eventAction) {
        long postId = comment.getPost().getId();
        UUID authorId = comment.getAuthorId();

        CommentPostEvent event = CommentPostEvent.builder()
                .postId(postId)
                .commentDto(redisCommentMapper.toDto(comment))
                .eventAction(eventAction)
                .build();
        kafkaCommentEventPublisher.publish(event);
        log.info("Comment event with PostID {} and AuthorID {} has been published", postId, authorId);
    }

    private Comment buildCommentExampleBy(long postId) {
        return Comment.builder()
                .post(Post.builder().id(postId).build())
                .build();
    }

    public List<Comment> findUnchecked(long afterId, int limit) {
        return commentRepository.findUnchecked(afterId, PageRequest.of(0, limit));
    }

    @Transactional
    public void saveCheck(Comment comment, boolean isClean) {
        commentRepository.saveCheck(comment.getId(), comment.getContent(), isClean, LocalDateTime.now());
    }

    @Transactional
    public Comment getComment(long commentId) {
        return commentRepository.findById(commentId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("Comment with ID: %d doesn't exist", commentId)));
    }
}