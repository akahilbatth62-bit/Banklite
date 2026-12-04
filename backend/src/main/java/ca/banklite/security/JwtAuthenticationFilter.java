package ca.banklite.security;

import ca.banklite.repository.RevokedTokenRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Runs once per HTTP request - like an Express middleware. If there is a valid
 * "Authorization: Bearer <jwt>" header, it tells Spring Security who the caller is.
 * If not, it does nothing; the security rules later decide whether that's allowed (401).
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final RevokedTokenRepository revokedTokens;

    public JwtAuthenticationFilter(JwtService jwtService, RevokedTokenRepository revokedTokens) {
        this.jwtService = jwtService;
        this.revokedTokens = revokedTokens;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && header.startsWith("Bearer ")) {
            jwtService.parse(header.substring(7))
                    // a logged-out token is treated exactly like an invalid one
                    .filter(parsed -> !revokedTokens.existsById(parsed.user().tokenId()))
                    .ifPresent(parsed -> {
                        AuthenticatedUser user = parsed.user();
                        var authority = new SimpleGrantedAuthority("ROLE_" + user.role().name());
                        var authentication = new UsernamePasswordAuthenticationToken(user, null, List.of(authority));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
        }
        chain.doFilter(request, response);
    }
}
