package faang.school.postservice.model.redis;

import faang.school.postservice.dto.PostPair;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.UUID;

@AllArgsConstructor
@NoArgsConstructor
@Builder
@Data
@RedisHash(value = "Feed", timeToLive = 86400)
public class RedisFeed implements Serializable {

    @Id
    private UUID userId;
    private LinkedHashSet<PostPair> posts;

    // Redis does not store empty collections, so an empty feed is read back with posts == null
    public LinkedHashSet<PostPair> getPosts() {
        if (posts == null) {
            posts = new LinkedHashSet<>();
        }
        return posts;
    }
}
