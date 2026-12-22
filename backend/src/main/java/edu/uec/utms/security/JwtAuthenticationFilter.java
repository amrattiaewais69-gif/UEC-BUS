package edu.uec.utms.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Parses the Bearer access token and builds the principal from the DATABASE
 * (roles + permissions) on every request — immediate revocation, no authority
 * taken from token claims (SECURITY.md §3).
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CurrentUserProvider currentUserProvider;

    public JwtAuthenticationFilter(JwtService jwtService, CurrentUserProvider currentUserProvider) {
        this.jwtService = jwtService;
        this.currentUserProvider = currentUserProvider;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = header.substring(7).trim();
            try {
                UUID userId = jwtService.parseUserId(token);
                CurrentUser user = currentUserProvider.load(userId);
                if (user != null) {
                    List<GrantedAuthority> authorities = new ArrayList<>(user.permissions().size() + user.roles().size());
                    user.permissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
                    user.roles().forEach(r -> authorities.add(new SimpleGrantedAuthority("ROLE_" + r)));
                    var authentication = new UsernamePasswordAuthenticationToken(user, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (JwtException | IllegalArgumentException ex) {
                // invalid/expired token -> remain anonymous; entry point returns 401
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
