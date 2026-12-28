package faang.school.postservice.messaging.notification;

import com.fasterxml.jackson.annotation.JsonFormat;
import faang.school.postservice.model.Comment;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.album.Album;

import java.time.Instant;
import java.util.UUID;

/** Tells notification_service that the receiver should hear about something. */
public record NotificationEvent(NotificationType type,
                                UUID receiverId,
                                UUID actorId,
                                Long postId,
                                Long commentId,
                                Long albumId,
                                String albumTitle,
                                @JsonFormat(shape = JsonFormat.Shape.STRING) Instant createdAt) {

    public static NotificationEvent postLiked(Post post, UUID actorId) {
        return new NotificationEvent(NotificationType.POST_LIKED, post.getAuthorId(), actorId,
                post.getId(), null, null, null, Instant.now());
    }

    public static NotificationEvent commentLiked(Comment comment, UUID actorId) {
        return new NotificationEvent(NotificationType.COMMENT_LIKED, comment.getAuthorId(), actorId,
                comment.getPost().getId(), comment.getId(), null, null, Instant.now());
    }

    public static NotificationEvent albumLiked(Album album, UUID actorId) {
        return new NotificationEvent(NotificationType.ALBUM_LIKED, album.getAuthorId(), actorId,
                null, null, album.getId(), album.getTitle(), Instant.now());
    }

    public static NotificationEvent postCommented(Comment comment) {
        return new NotificationEvent(NotificationType.POST_COMMENTED, comment.getPost().getAuthorId(),
                comment.getAuthorId(), comment.getPost().getId(), comment.getId(), null, null, Instant.now());
    }
}
