package faang.school.postservice.model.redis;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RedisFeedTest {

    @Test
    void postsAreEmptyWhenRedisReturnsNullTest() {
        RedisFeed feed = new RedisFeed(new UUID(0L, 1L), null);

        assertTrue(feed.getPosts().isEmpty());
    }
}
