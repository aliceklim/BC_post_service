package faang.school.postservice.service;

import faang.school.postservice.config.context.UserContext;
import faang.school.postservice.dto.like.LikesDto;
import faang.school.postservice.exception.DataValidationException;
import faang.school.postservice.exception.EntityNotFoundException;
import faang.school.postservice.messaging.achievement.ActivityChanged;
import faang.school.postservice.messaging.achievement.ActivityType;
import faang.school.postservice.messaging.notification.NotificationEvent;
import faang.school.postservice.model.Comment;
import faang.school.postservice.model.Post;
import faang.school.postservice.model.album.Album;
import faang.school.postservice.repository.CommentRepository;
import faang.school.postservice.repository.LikeRepository;
import faang.school.postservice.repository.LikeRepository.LatestLike;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.util.stream.Collectors.groupingBy;

/** Everyone can like each published post, and each comment on it, once. */
@Service
@RequiredArgsConstructor
public class LikeService {
    private static final int LATEST_PEOPLE = 5;
    private static final int MAX_IDS = 100;

    private final LikeRepository likeRepository;
    private final CommentRepository commentRepository;
    private final PostService postService;
    private final AlbumService albumService;
    private final ApplicationEventPublisher events;
    private final UserContext userContext;

    @Transactional
    public LikesDto likePost(long postId) {
        UUID userId = userContext.getUserId();
        Post post = postService.findAlreadyPublishedAndNotDeletedPost(postId)
                .orElseThrow(() -> new EntityNotFoundException(String.format("PostID: %d, doesn't exist", postId)));

        boolean isNew = likeRepository.likePost(postId, userId) > 0;
        if (isNew) {
            events.publishEvent(NotificationEvent.postLiked(post, userId));
            events.publishEvent(new ActivityChanged(ActivityType.POST_LIKES, post.getAuthorId()));
        }
        return getPostLikes(List.of(postId)).get(0);
    }

    @Transactional
    public LikesDto unlikePost(long postId) {
        likeRepository.unlikePost(postId, userContext.getUserId());
        postService.findAlreadyPublishedAndNotDeletedPost(postId).ifPresent(post ->
                events.publishEvent(new ActivityChanged(ActivityType.POST_LIKES, post.getAuthorId())));
        return getPostLikes(List.of(postId)).get(0);
    }

    @Transactional
    public LikesDto likeComment(long commentId) {
        UUID userId = userContext.getUserId();
        Comment comment = commentRepository.findById(commentId)
                .filter(found -> found.getPost().isPublished() && !found.getPost().isDeleted())
                .orElseThrow(() -> new EntityNotFoundException(
                        String.format("CommentID: %d, doesn't exist", commentId)));

        boolean isNew = likeRepository.likeComment(commentId, userId) > 0;
        if (isNew) {
            events.publishEvent(NotificationEvent.commentLiked(comment, userId));
        }
        return getCommentLikes(List.of(commentId)).get(0);
    }

    @Transactional
    public LikesDto unlikeComment(long commentId) {
        likeRepository.unlikeComment(commentId, userContext.getUserId());
        return getCommentLikes(List.of(commentId)).get(0);
    }

    @Transactional
    public LikesDto likeAlbum(long albumId) {
        UUID userId = userContext.getUserId();
        Album album = albumService.findVisibleAlbum(albumId);

        boolean isNew = likeRepository.likeAlbum(albumId, userId) > 0;
        if (isNew) {
            events.publishEvent(NotificationEvent.albumLiked(album, userId));
        }
        return getAlbumLikes(List.of(albumId)).get(0);
    }

    /** Also works when the album is hidden from the user by now. */
    @Transactional
    public LikesDto unlikeAlbum(long albumId) {
        likeRepository.unlikeAlbum(albumId, userContext.getUserId());
        return getAlbumLikes(List.of(albumId)).get(0);
    }

    @Transactional(readOnly = true)
    public List<LikesDto> getPostLikes(List<Long> postIds) {
        validateAmount(postIds);
        return toDtos(postIds, likeRepository.findLatestOfPosts(postIds, userContext.getUserId(), LATEST_PEOPLE));
    }

    @Transactional(readOnly = true)
    public List<LikesDto> getCommentLikes(List<Long> commentIds) {
        validateAmount(commentIds);
        return toDtos(commentIds,
                likeRepository.findLatestOfComments(commentIds, userContext.getUserId(), LATEST_PEOPLE));
    }

    @Transactional(readOnly = true)
    public List<LikesDto> getAlbumLikes(List<Long> albumIds) {
        validateAmount(albumIds);
        List<Long> visibleIds = albumService.keepVisible(albumIds);
        return toDtos(albumIds, visibleIds.isEmpty() ? List.of()
                : likeRepository.findLatestOfAlbums(visibleIds, userContext.getUserId(), LATEST_PEOPLE));
    }

    private void validateAmount(List<Long> ids) {
        if (ids.isEmpty() || ids.size() > MAX_IDS) {
            throw new DataValidationException(String.format("Ask for 1 to %d IDs at a time", MAX_IDS));
        }
    }

    /** Things without likes, hidden or unknown, all get the same answer: 0 likes. */
    private List<LikesDto> toDtos(List<Long> ids, List<LatestLike> latestLikes) {
        Map<Long, List<LatestLike>> likesById = latestLikes.stream().collect(groupingBy(LatestLike::getTargetId));
        return ids.stream().distinct().map(id -> {
            List<LatestLike> likes = likesById.getOrDefault(id, List.of());
            if (likes.isEmpty()) {
                return new LikesDto(id, 0, false, List.of());
            }
            LatestLike latest = likes.get(0);
            return new LikesDto(id, latest.getTotal(), latest.getLikedByViewer(),
                    likes.stream().map(LatestLike::getUserId).toList());
        }).toList();
    }
}
