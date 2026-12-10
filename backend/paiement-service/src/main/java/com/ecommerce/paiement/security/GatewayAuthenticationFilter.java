package com.ecommerce.paiement.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;

/**
 * Construit l'objet {@code Authentication} à partir des en-têtes d'identité posés par Kong.
 * <p>
 * Le JWT a déjà été vérifié par la gateway : le service fait confiance aux en-têtes
 * <b>uniquement</b> si le secret partagé {@code X-Gateway-Secret} est correct.
 * Sinon la requête reste anonyme et la filter chain répond 401.
 */
public class GatewayAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(GatewayAuthenticationFilter.class);
    private static final String ROLE_PREFIX = "ROLE_";

    private final byte[] sharedSecret;

    public GatewayAuthenticationFilter(String sharedSecret) {
        this.sharedSecret = sharedSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String username = request.getHeader(GatewayHeaders.USER_NAME);

        if (StringUtils.hasText(username)) {
            if (provientDeLaGateway(request)) {
                authentifier(request, username);
            } else {
                log.warn("En-têtes d'identité refusés : secret de gateway absent ou invalide ({} {})",
                        request.getMethod(), request.getRequestURI());
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean provientDeLaGateway(HttpServletRequest request) {
        String secret = request.getHeader(GatewayHeaders.GATEWAY_SECRET);
        // Comparaison en temps constant
        return secret != null && MessageDigest.isEqual(sharedSecret, secret.getBytes(StandardCharsets.UTF_8));
    }

    private void authentifier(HttpServletRequest request, String username) {
        GatewayUser principal = new GatewayUser(request.getHeader(GatewayHeaders.USER_ID), username);
        var authentication = new PreAuthenticatedAuthenticationToken(principal, null, extraireRoles(request));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    private List<GrantedAuthority> extraireRoles(HttpServletRequest request) {
        String roles = request.getHeader(GatewayHeaders.USER_ROLES);
        if (!StringUtils.hasText(roles)) {
            return List.of();
        }
        return Arrays.stream(roles.split(","))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(ROLE_PREFIX + role))
                .toList();
    }
}
