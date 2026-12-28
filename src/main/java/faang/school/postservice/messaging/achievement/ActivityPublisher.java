package faang.school.postservice.messaging.achievement;

import faang.school.postservice.messaging.notification.BackgroundKafkaTemplate;
import faang.school.postservice.repository.CommentRepository;
import faang.school.postservice.repository.LikeRepository;
import faang.school.postservice.repository.PostRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Instant;
import java.util.UUID;

/**
 * Publish an ActivityChanged with Spring's ApplicationEventPublisher, inside a transaction.
 * The total is counted in the background once the change is saved, so users never wait for it.
 */
@Component
public class ActivityPublisher {
    private final BackgroundKafkaTemplate kafkaTemplate;
    private final PostRepository postRepository;
    private final LikeRepository likeRepository;
    private final CommentRepository commentRepository;
    private final String topic;

    public ActivityPublisher(BackgroundKafkaTemplate kafkaTemplate,
                             PostRepository postRepository,
                             LikeRepository likeRepository,
                             CommentRepository commentRepository,
                             @Value("${achievements.topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.postRepository = postRepository;
        this.likeRepository = likeRepository;
        this.commentRepository = commentRepository;
        this.topic = topic;
    }

    @TransactionalEventListener
    public void send(ActivityChanged change) {
        // Posts of projects have no author
        if (change.userId() == null) {
            return;
        }
        kafkaTemplate.sendCounted(topic, () -> new ActivityTotalEvent(
                change.type(), change.userId(), count(change.type(), change.userId()), Instant.now()));
    }

    private long count(ActivityType type, UUID userId) {
        return switch (type) {
            case POSTS_PUBLISHED -> postRepository.countByAuthorIdAndPublishedTrueAndDeletedFalseAndVerifiedTrue(userId);
            case POST_LIKES -> likeRepository.countFromOthersOnPostsOf(userId);
            case POST_COMMENTS -> commentRepository.countFromOthersOnPostsOf(userId);
        };
    }
}
