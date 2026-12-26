package faang.school.postservice.repository.redis;

import faang.school.postservice.model.redis.RedisUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.CrudRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface RedisUserRepository extends CrudRepository<RedisUser, UUID> {
}
