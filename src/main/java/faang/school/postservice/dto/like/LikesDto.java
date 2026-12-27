package faang.school.postservice.dto.like;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

/** The likes of one post or comment. */
public record LikesDto(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "ID of the post or comment") long id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long count,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean likedByMe,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Up to 5 people, the latest first")
        List<UUID> latestUserIds) {
}
