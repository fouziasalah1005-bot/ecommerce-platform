package com.ecommerce.commande.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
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
    private static final String CORRELATION_ID_HEADER = "X-Correlation-ID";
    private static final String MDC_CORRELATION_ID = "correlationId";
    private static final String MDC_USER_ID = "userId";

    private final byte[] sharedSecret;

    public GatewayAuthenticationFilter(String sharedSecret) {
        this.sharedSecret = sharedSecret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String userId = request.getHeader(GatewayHeaders.USER_ID);
        // Les sondes (/actuator) appellent toutes les quelques secondes : on ne trace que les appels d'API.
        boolean tracer = request.getRequestURI().startsWith("/api/");
        long debut = System.currentTimeMillis();

        // MDC : valeurs attachées au thread de la requête et ajoutées à CHAQUE ligne de log (voir logging.pattern
        // dans application.yml). X-Correlation-ID est posé par Kong : le même id se retrouve dans les logs de Kong,
        // de commande-service et de paiement-service, ce qui permet de suivre une requête de bout en bout.
        MDC.put(MDC_CORRELATION_ID, valeurOuTiret(request.getHeader(CORRELATION_ID_HEADER)));
        MDC.put(MDC_USER_ID, "-");
        try {
            // Pas de X_USER_ID : aucune identité annoncée, la requête reste anonyme (401, sauf endpoints publics).
            // X_USER_ID présent mais secret faux : quelqu'un a contourné Kong et forgé ses en-têtes ; on les ignore.
            if (StringUtils.hasText(userId)) {
                if (provientDeLaGateway(request)) {
                    authentifier(request, userId);
                    MDC.put(MDC_USER_ID, userId);
                } else {
                    log.warn("En-têtes d'identité refusés : secret de gateway absent ou invalide ({} {})",
                            request.getMethod(), request.getRequestURI());
                }
            }
            if (tracer) {
                log.info("--> {} {} rôles={}", request.getMethod(), cheminComplet(request),
                        valeurOuTiret(request.getHeader(GatewayHeaders.ROLE_ID)));
            }
            // Dans tous les cas, on passe au filtre suivant : c'est la suite de la chaîne qui répond 401 si besoin.
            filterChain.doFilter(request, response);
        } finally {
            if (tracer) {
                tracerReponse(request, response.getStatus(), System.currentTimeMillis() - debut);
            }
            // Le thread retourne dans le pool de Tomcat : on vide le MDC pour ne pas polluer la requête suivante.
            MDC.clear();
        }
    }

    // 401 = la chaîne n'a trouvé aucun utilisateur ; 403 = un @PreAuthorize a refusé ; 429 n'arrive jamais ici (Kong).
    private void tracerReponse(HttpServletRequest request, int status, long dureeMs) {
        String cause = switch (status) {
            case 401 -> " (non authentifié : pas d'identité valide venant de Kong)";
            case 403 -> " (authentifié mais rôle ou propriétaire refusé par @PreAuthorize)";
            default -> "";
        };
        if (status >= 400) {
            log.warn("<-- {} {} {} en {} ms{}", status, request.getMethod(), request.getRequestURI(), dureeMs, cause);
        } else {
            log.info("<-- {} {} {} en {} ms", status, request.getMethod(), request.getRequestURI(), dureeMs);
        }
    }

    private static String cheminComplet(HttpServletRequest request) {
        return request.getQueryString() == null ? request.getRequestURI()
                : request.getRequestURI() + "?" + request.getQueryString();
    }

    private static String valeurOuTiret(String valeur) {
        return StringUtils.hasText(valeur) ? valeur : "-";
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
