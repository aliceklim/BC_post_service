package faang.school.postservice.dto.kafka;

import faang.school.postservice.dto.PostPair;
import lombok.Builder;

import java.util.UUID;

@Builder
public record HeatFeedEvent(
        UUID userId,
        PostPair postPair) {
}
