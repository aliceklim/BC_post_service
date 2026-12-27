package faang.school.postservice.client;

import feign.RequestTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class LoginTokenInterceptorTest {
    private final OAuth2AuthorizedClientManager serviceLogin = mock(OAuth2AuthorizedClientManager.class);
    private final LoginTokenInterceptor interceptor = new LoginTokenInterceptor(serviceLogin);
    private final RequestTemplate request = new RequestTemplate();

    @AfterEach
    void logOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void passesOnTokenOfLoggedInUser() {
        Jwt token = Jwt.withTokenValue("user-token").header("alg", "RS256").subject("alice").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(token));

        interceptor.apply(request);

        assertThat(request.headers().get("Authorization")).containsExactly("Bearer user-token");
        verifyNoInteractions(serviceLogin);
    }

    @Test
    void usesOwnLoginInBackgroundWork() {
        ClientRegistration client = ClientRegistration.withRegistrationId("post-service").clientId("post-service")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS).tokenUri("http://keycloak/token").build();
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "service-token",
                Instant.now(), Instant.now().plusSeconds(60));
        when(serviceLogin.authorize(any())).thenReturn(new OAuth2AuthorizedClient(client, "post-service", token));

        interceptor.apply(request);

        assertThat(request.headers().get("Authorization")).containsExactly("Bearer service-token");
    }

    @Test
    void sendsNothingWhenServiceCannotLogIn() {
        assertThatThrownBy(() -> interceptor.apply(request)).isInstanceOf(IllegalStateException.class);
    }
}
