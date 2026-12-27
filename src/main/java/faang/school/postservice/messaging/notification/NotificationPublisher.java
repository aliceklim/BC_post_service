package faang.school.postservice.messaging.notification;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Publish a NotificationEvent with Spring's ApplicationEventPublisher, inside a transaction.
 * It is sent once the change is saved, so nobody hears about something that failed.
 */
@Component
public class NotificationPublisher {
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final String topic;

    public NotificationPublisher(KafkaTemplate<String, Object> kafkaTemplate,
                                 @Value("${notifications.topic}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    @TransactionalEventListener
    public void send(NotificationEvent event) {
        // Posts of projects have no author, and nobody needs to hear about their own actions
        if (event.receiverId() != null && !event.receiverId().equals(event.actorId())) {
            kafkaTemplate.send(topic, event);
        }
    }
}
