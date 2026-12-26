package faang.school.postservice.dto.kafka;

import faang.school.postservice.dto.PostPair;
import lombok.Builder;

import java.util.List;
import java.util.UUID;

@Builder
public record PostEvent(
        PostPair postPair,
        List<UUID> followersIds,
        EventAction eventAction) {
}
