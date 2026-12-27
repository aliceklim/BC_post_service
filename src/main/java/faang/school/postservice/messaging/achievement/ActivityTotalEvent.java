package faang.school.postservice.messaging.achievement;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Instant;
import java.util.UUID;

/** Tells achievement_service the total so far, for example "Bob has 7 followers". */
public record ActivityTotalEvent(ActivityType type,
                                 UUID userId,
                                 long total,
                                 @JsonFormat(shape = JsonFormat.Shape.STRING) Instant countedAt) {
}
