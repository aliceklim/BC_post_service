package faang.school.postservice.model.redis;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Version;
import org.springframework.data.redis.core.RedisHash;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@NoArgsConstructor
@Data
@Builder
@RedisHash(value = "Users", timeToLive = 86400)
public class RedisUser implements Serializable {

    @Id
    private UUID userId;
    private String username;
    private String name;
    private String surname;
    private String email;
    private String phone;
    private String city;
    private String smallFileId;
    private List<UUID> followerIds;
    private List<UUID> followeeIds;
    @Version
    private int version;

    public synchronized void incrementUserVersion() {
        version++;
    }
}
