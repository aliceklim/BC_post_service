package faang.school.postservice.dto.kafka;

import lombok.Builder;

import java.util.UUID;

@Builder
public record LikeEvent(
        Long postId,
        Long commentId,
        UUID authorId,
        LikeAction likeAction
) {
}
