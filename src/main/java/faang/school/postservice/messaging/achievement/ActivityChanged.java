package faang.school.postservice.messaging.achievement;

import java.util.UUID;

/** Something happened that may change this total of the user. */
public record ActivityChanged(ActivityType type, UUID userId) {
}
