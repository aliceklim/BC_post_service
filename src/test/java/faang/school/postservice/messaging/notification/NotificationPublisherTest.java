package faang.school.postservice.messaging.notification;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class NotificationPublisherTest {
    private static final UUID ALICE = new UUID(0L, 1L);
    private static final UUID BOB = new UUID(0L, 2L);

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, Object> kafkaTemplate = mock(KafkaTemplate.class);
    private final NotificationPublisher publisher = new NotificationPublisher(kafkaTemplate, "notifications");

    @Test
    void sendsOnlyWhenSomeoneElseShouldHearAboutIt() {
        publisher.send(postLiked(ALICE, BOB));
        publisher.send(postLiked(ALICE, ALICE));
        publisher.send(postLiked(null, BOB));

        verify(kafkaTemplate).send("notifications", postLiked(ALICE, BOB));
        verifyNoMoreInteractions(kafkaTemplate);
    }

    /** notification_service reads exactly this. */
    @Test
    void writesAgreedFormat() {
        try (JsonSerializer<NotificationEvent> serializer = new JsonSerializer<>()) {
            assertEquals("{\"type\":\"POST_LIKED\",\"receiverId\":\"00000000-0000-0000-0000-000000000001\","
                            + "\"actorId\":\"00000000-0000-0000-0000-000000000002\",\"postId\":7,\"commentId\":null,"
                            + "\"albumId\":null,\"albumTitle\":null,"
                            + "\"createdAt\":\"2026-12-27T10:00:00Z\"}",
                    new String(serializer.serialize("notifications", postLiked(ALICE, BOB)), StandardCharsets.UTF_8));
        }
    }

    private NotificationEvent postLiked(UUID receiverId, UUID actorId) {
        return new NotificationEvent(NotificationType.POST_LIKED, receiverId, actorId, 7L, null, null, null,
                Instant.parse("2026-12-27T10:00:00Z"));
    }
}
