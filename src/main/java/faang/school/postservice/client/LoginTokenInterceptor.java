package faang.school.postservice.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/** Passes on the token of the logged-in user. In background work there is no user, so the service uses its own login. */
@RequiredArgsConstructor
public class LoginTokenInterceptor implements RequestInterceptor {
    private static final String SERVICE_LOGIN = "post-service";

    private final OAuth2AuthorizedClientManager serviceLogin;

    @Override
    public void apply(RequestTemplate template) {
        template.header(HttpHeaders.AUTHORIZATION, "Bearer " + token());
    }

    private String token() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken user) {
            return user.getToken().getTokenValue();
        }
        OAuth2AuthorizedClient service = serviceLogin.authorize(
                OAuth2AuthorizeRequest.withClientRegistrationId(SERVICE_LOGIN).principal(SERVICE_LOGIN).build());
        if (service == null) {
            throw new IllegalStateException("post_service could not log in to Keycloak");
        }
        return service.getAccessToken().getTokenValue();
    }
}
