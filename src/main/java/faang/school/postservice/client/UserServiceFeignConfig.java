package faang.school.postservice.client;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;

/** Not a @Configuration, so that our login tokens are only ever sent to user_service. */
public class UserServiceFeignConfig {

    @Bean
    public RequestInterceptor loginTokenInterceptor(OAuth2AuthorizedClientManager serviceLogin) {
        return new LoginTokenInterceptor(serviceLogin);
    }
}
