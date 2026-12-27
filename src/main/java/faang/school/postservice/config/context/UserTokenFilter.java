package faang.school.postservice.config.context;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import faang.school.postservice.config.security.SecurityConfig;

import java.io.IOException;
import java.util.UUID;

/**
 * Puts the logged-in user into the UserContext. The ID comes from the login token, which Spring Security has
 * already checked at this point. Requests from another service have no user.
 */
@Component
@RequiredArgsConstructor
public class UserTokenFilter extends OncePerRequestFilter {

    private final UserContext userContext;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication login = SecurityContextHolder.getContext().getAuthentication();
        if (login instanceof JwtAuthenticationToken token && token.getAuthorities().contains(SecurityConfig.USER)) {
            userContext.setUserId(UUID.fromString(token.getToken().getSubject()));
        }
        try {
            chain.doFilter(request, response);
        } finally {
            userContext.clear();
        }
    }
}
