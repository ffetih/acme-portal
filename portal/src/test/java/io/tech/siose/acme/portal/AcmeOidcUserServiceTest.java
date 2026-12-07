package io.tech.siose.acme.portal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

@DisplayName("AcmeOidcUserService maps validated access token realm_access.roles")
class AcmeOidcUserServiceTest {

    @Test
    @DisplayName("Validates access token via JwtDecoder and maps realm_access.roles to ROLE_* authorities")
    void mapsValidatedAccessTokenRoles() {
        Jwt decodedAccessToken = Jwt.withTokenValue("access-token-value")
                .header("alg", "RS256")
                .claim("sub", "user-1")
                .claim("realm_access", Map.of("roles", List.of("orders:read", "portal:admin")))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        JwtDecoder decoder = token -> decodedAccessToken;

        OidcUserRequest request = sampleRequest();
        OidcUser delegateUser = new DefaultOidcUser(
                Set.of(new SimpleGrantedAuthority("OIDC_USER")), request.getIdToken(), "preferred_username");

        AcmeOidcUserService service = new AcmeOidcUserService(req -> delegateUser, decoder);

        OidcUser loaded = service.loadUser(request);

        assertThat(loaded.getName()).isEqualTo("alice");
        assertThat(loaded.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("OIDC_USER", "ROLE_orders:read", "ROLE_portal:admin");
    }

    @Test
    @DisplayName("Rejects login when access token fails JwtDecoder validation")
    void rejectsInvalidAccessToken() {
        JwtDecoder failingDecoder = token -> {
            throw new BadJwtException("Invalid signature");
        };

        OidcUserRequest request = sampleRequest();
        OidcUser delegateUser = new DefaultOidcUser(
                Set.of(new SimpleGrantedAuthority("OIDC_USER")), request.getIdToken(), "preferred_username");

        AcmeOidcUserService service = new AcmeOidcUserService(req -> delegateUser, failingDecoder);

        assertThatThrownBy(() -> service.loadUser(request))
                .isInstanceOf(OAuth2AuthenticationException.class)
                .hasMessageContaining("Failed to validate access token");
    }

    private static OidcUserRequest sampleRequest() {
        ClientRegistration registration = ClientRegistration.withRegistrationId("acme")
                .clientId("acme-portal")
                .clientSecret("test-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost:8081/login/oauth2/code/acme")
                .authorizationUri("http://localhost:8180/realms/acme/protocol/openid-connect/auth")
                .tokenUri("http://localhost:8180/realms/acme/protocol/openid-connect/token")
                .userNameAttributeName("preferred_username")
                .build();
        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "access-token-value",
                Instant.now(),
                Instant.now().plusSeconds(300));
        OidcIdToken idToken = new OidcIdToken(
                "id-token-value",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("sub", "user-1", "preferred_username", "alice"));
        return new OidcUserRequest(registration, accessToken, idToken);
    }
}
