package faang.school.postservice.dto.post;

import lombok.Builder;

import java.util.UUID;


@Builder
public record PostViewEvent(Long postId, UUID authorId) {
}
