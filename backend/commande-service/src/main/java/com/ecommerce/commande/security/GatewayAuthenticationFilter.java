package com.ecommerce.commande.security;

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

// ÉTAPE 7 — Premier code du backend à voir la requête : il transforme les en-têtes de Kong en utilisateur connecté.
//
// Spring Security garde l'utilisateur de la requête en cours dans le SecurityContext. Tant qu'il est vide,
// la requête est anonyme. Ce filtre le remplit, mais seulement si la requête vient bien de Kong.
// Ensuite :
//   - SecurityConfig exige un utilisateur authentifié : une requête restée anonyme reçoit 401 ;
//   - les @PreAuthorize des controllers lisent ce même utilisateur pour accorder ou refuser (403).
// OncePerRequestFilter : exécuté une seule fois par requête.
public class GatewayAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(GatewayAuthenticationFilter.class);
    // Spring distingue rôles et permissions par ce préfixe : hasRole('ADMIN') cherche l'autorité "ROLE_ADMIN".
    private static final String ROLE_PREFIX = "ROLE_";

    private final byte[] sharedSecret;

    public GatewayAuthenticationFilter(String sharedSecret) {
        this.sharedSecret = sharedSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String userId = request.getHeader(GatewayHeaders.USER_ID);

        // Pas de X_USER_ID : aucune identité annoncée, la requête reste anonyme (401, sauf endpoints publics).
        // X_USER_ID présent mais secret faux : quelqu'un a contourné Kong et forgé ses en-têtes ; on les ignore.

        if (StringUtils.hasText(userId)) {
            if (provientDeLaGateway(request)) {
                authentifier(request, userId);
            } else {
                log.warn("En-têtes d'identité refusés : secret de gateway absent ou invalide ({} {})",
                        request.getMethod(), request.getRequestURI());
            }
        }
        // Dans tous les cas, on passe au filtre suivant : c'est la suite de la chaîne qui répond 401 si besoin.
        filterChain.doFilter(request, response);
    }

    private boolean provientDeLaGateway(HttpServletRequest request) {
        String secret = request.getHeader(GatewayHeaders.GATEWAY_SECRET);
        // MessageDigest.isEqual compare toujours tous les octets : la durée ne dépend pas du nombre de caractères justes.
        // Avec equals(), un attaquant pourrait deviner le secret caractère par caractère en mesurant les temps de réponse.
        return secret != null && MessageDigest.isEqual(sharedSecret, secret.getBytes(StandardCharsets.UTF_8));
    }

    // Construit l'Authentication. "PreAuthenticated" signifie que l'authentification a eu lieu AILLEURS :
    // Keycloak a vérifié le mot de passe, Kong a vérifié le jeton. Ici, on enregistre seulement le résultat.
    // Pas de mot de passe (credentials = null), pas de session : tout est reconstruit à chaque requête (STATELESS).
    private void authentifier(HttpServletRequest request, String userId) {
        GatewayUser principal = new GatewayUser(userId);
        var authentication = new PreAuthenticatedAuthenticationToken(principal, null, extraireRoles(request));
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    // "CLIENT,offline_access" devient [ROLE_CLIENT, ROLE_offline_access]. Seuls CLIENT, ADMIN et SERVICE
    // sont utilisés dans les règles ; les rôles techniques de Keycloak sont présents mais ne servent à rien.
    private List<GrantedAuthority> extraireRoles(HttpServletRequest request) {
        String roles = request.getHeader(GatewayHeaders.ROLE_ID);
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
