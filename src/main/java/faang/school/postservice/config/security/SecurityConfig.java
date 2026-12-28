package faang.school.postservice.config.security;

import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Every request needs a valid login token from Keycloak.
 * Only the addresses listed here are open. Before you add one, check that it is safe:
 * the closed ones include project drafts and all posts of a user with drafts, which check nothing.
 */
@Configuration
public class SecurityConfig {
    public static final GrantedAuthority USER = new SimpleGrantedAuthority("ROLE_USER");
    private static final GrantedAuthority SERVICE = new SimpleGrantedAuthority("ROLE_SERVICE");

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        var tokenConverter = new JwtAuthenticationConverter();
        tokenConverter.setJwtGrantedAuthoritiesConverter(SecurityConfig::roles);

        return http
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error").permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/feed",
                                "/api/v1/posts/likes",
                                "/api/v1/posts/*",
                                "/api/v1/posts/*/pictures/*",
                                "/api/v1/posts/drafts/users/*",
                                "/api/v1/posts/all/author/*/published",
                                "/api/v1/albums",
                                "/api/v1/albums/*",
                                "/api/v1/albums/*/posts",
                                "/api/v1/albums/likes",
                                "/api/v1/albums/mine/with-post/*",
                                "/api/v1/comments/likes",
                                "/api/v1/comments/counts",
                                "/api/v1/comments/*").hasRole("USER")
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/posts/drafts",
                                "/api/v1/posts/*/publish",
                                "/api/v1/posts/*/pictures",
                                "/api/v1/albums",
                                "/api/v1/comments/new").hasRole("USER")
                        .requestMatchers(HttpMethod.PUT,
                                "/api/v1/posts/edit",
                                "/api/v1/posts/*/soft-delete",
                                "/api/v1/posts/*/like",
                                "/api/v1/albums/*",
                                "/api/v1/albums/*/posts/*",
                                "/api/v1/albums/*/like",
                                "/api/v1/comments/edit",
                                "/api/v1/comments/*/like").hasRole("USER")
                        .requestMatchers(HttpMethod.DELETE,
                                "/api/v1/posts/*/like",
                                "/api/v1/posts/*/pictures/*",
                                "/api/v1/albums/*",
                                "/api/v1/albums/*/posts/*",
                                "/api/v1/albums/*/like",
                                "/api/v1/comments/*",
                                "/api/v1/comments/*/like").hasRole("USER")
                        // Heavy work for all users, so people can't start it
                        .requestMatchers(HttpMethod.POST, "/api/v1/heat-feed").hasRole("SERVICE")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(tokenConverter)))
                // No cookies here, so there is no session to protect. The gateway has the CSRF protection.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    /** Services log in with their own Keycloak client, which has the realm role "service". */
    private static Collection<GrantedAuthority> roles(Jwt token) {
        Map<String, Object> realmAccess = token.getClaimAsMap("realm_access");
        boolean isService = realmAccess != null
                && realmAccess.get("roles") instanceof Collection<?> roles && roles.contains("service");
        return List.of(isService ? SERVICE : USER);
    }
}
