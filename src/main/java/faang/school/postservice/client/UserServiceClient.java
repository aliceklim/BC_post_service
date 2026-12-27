package faang.school.postservice.client;

import faang.school.postservice.dto.user.UserDto;
import faang.school.postservice.util.SimplePage;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@FeignClient(name = "user-service", url = "${user-service.host}:${user-service.port}",
        configuration = UserServiceFeignConfig.class)
public interface UserServiceClient {

    @GetMapping("/api/v1/users/{userId}")
    UserDto getUser(@PathVariable UUID userId);

    @GetMapping("/api/v1/users")
    SimplePage<UserDto> getAllUsers(Pageable pageable);
}