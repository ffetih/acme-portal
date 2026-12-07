package io.tech.siose.acme.portal;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

/**
 * Loads the OIDC user and maps tenant roles from the validated access token ({@code realm_access.roles})
 * into {@code ROLE_*} authorities.
 */
class AcmeOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    static final String ROLE_PREFIX = "ROLE_";

    private final OAuth2UserService<OidcUserRequest, OidcUser> delegate;
    private final JwtDecoder accessTokenDecoder;

    AcmeOidcUserService(JwtDecoder accessTokenDecoder) {
        this(new OidcUserService(), accessTokenDecoder);
    }

    AcmeOidcUserService(OAuth2UserService<OidcUserRequest, OidcUser> delegate, JwtDecoder accessTokenDecoder) {
        this.delegate = Objects.requireNonNull(delegate, "delegate must not be null");
        this.accessTokenDecoder = Objects.requireNonNull(accessTokenDecoder, "accessTokenDecoder must not be null");
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = delegate.loadUser(userRequest);
        Jwt accessToken = decodeAccessToken(userRequest);

        Set<GrantedAuthority> authorities = new LinkedHashSet<>(oidcUser.getAuthorities());
        for (String role : extractRealmRoles(accessToken)) {
            authorities.add(new SimpleGrantedAuthority(ROLE_PREFIX + role));
        }

        String nameAttributeKey = userRequest
                .getClientRegistration()
                .getProviderDetails()
                .getUserInfoEndpoint()
                .getUserNameAttributeName();
        if (nameAttributeKey == null || nameAttributeKey.isBlank()) {
            return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo());
        }
        return new DefaultOidcUser(authorities, oidcUser.getIdToken(), oidcUser.getUserInfo(), nameAttributeKey);
    }

    private Jwt decodeAccessToken(OidcUserRequest userRequest) {
        try {
            return accessTokenDecoder.decode(userRequest.getAccessToken().getTokenValue());
        } catch (JwtException ex) {
            OAuth2Error error = new OAuth2Error("invalid_token", "Failed to validate access token", null);
            throw new OAuth2AuthenticationException(error, error.getDescription(), ex);
        }
    }

    @SuppressWarnings("unchecked")
    private static Collection<String> extractRealmRoles(Jwt jwt) {
        Object claim = jwt.getClaim("realm_access");
        if (!(claim instanceof Map<?, ?> realmAccess)) {
            return Set.of();
        }
        Object roles = realmAccess.get("roles");
        if (!(roles instanceof Collection<?> list)) {
            return Set.of();
        }
        Set<String> result = new LinkedHashSet<>();
        for (Object item : list) {
            if (item instanceof String role && !role.isBlank()) {
                result.add(role);
            }
        }
        return result;
    }
}
