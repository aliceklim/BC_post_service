package faang.school.postservice.client;

import faang.school.postservice.config.context.UserContext;
import org.springframework.context.annotation.Bean;

/** For services that do not check login tokens yet. Not a @Configuration, so that it only applies where it is named. */
public class FeignConfig {

    @Bean
    public FeignUserInterceptor feignUserInterceptor(UserContext userContext) {
        return new FeignUserInterceptor(userContext);
    }
}
