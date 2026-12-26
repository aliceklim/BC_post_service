package faang.school.postservice.dto.redis;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.UUID;

@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class RedisUserDto {

    private UUID userId;
    private String username;
    private String name;
    private String surname;
    private String email;
    private String phone;
    private String city;
    private List<UUID> followerIds;
    private List<UUID> followeeIds;
}
