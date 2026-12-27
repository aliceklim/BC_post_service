package faang.school.postservice.messaging.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.support.SendResult;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Sends messages in the background and in order. The normal template can wait a minute when Kafka is off,
 * and then fails, so users would wait and see an error although their like or comment is fine.
 */
@Slf4j
public class BackgroundKafkaTemplate extends KafkaTemplate<String, Object> {
    private static final int MAX_WAITING = 1000;

    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(MAX_WAITING), task -> new Thread(task, "kafka-sender"));

    public BackgroundKafkaTemplate(ProducerFactory<String, Object> producerFactory) {
        super(producerFactory);
    }

    @Override
    public CompletableFuture<SendResult<String, Object>> send(String topic, Object message) {
        return sendCounted(topic, () -> message);
    }

    /** Also creates the message in the background, for messages that need a database query. */
    public CompletableFuture<SendResult<String, Object>> sendCounted(String topic, Supplier<?> message) {
        CompletableFuture<SendResult<String, Object>> result;
        try {
            result = CompletableFuture.supplyAsync(() -> super.send(topic, message.get()), sender)
                    .thenCompose(sent -> sent);
        } catch (RejectedExecutionException e) {
            result = CompletableFuture.failedFuture(e);
        }
        return result.whenComplete((sent, error) -> {
            if (error != null) {
                log.error("Could not send a message to the Kafka topic {}", topic, error);
            }
        });
    }

    /** Sends what is still waiting before the service stops. */
    @Override
    public void destroy() {
        sender.shutdown();
        try {
            if (!sender.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("Stopped with {} unsent Kafka messages", sender.shutdownNow().size());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        super.destroy();
    }
}
