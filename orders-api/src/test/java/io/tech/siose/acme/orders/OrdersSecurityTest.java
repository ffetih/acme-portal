package io.tech.siose.acme.orders;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

@DisplayName("OrdersSecurityConfiguration enforces issuer and intra-tenant azp allowlist (ADR-0011)")
class OrdersSecurityTest {

    private static final String ACME_ISSUER = "http://localhost:8180/realms/acme";
    private final OAuth2TokenValidator<Jwt> validator =
            OrdersSecurityConfiguration.jwtValidator(ACME_ISSUER, Set.of("acme-portal"));

    @Test
    @DisplayName("Accepts valid Acme token issued to allowed azp (acme-portal)")
    void acceptsMatchingIssuerAndAllowedAzp() {
        OAuth2TokenValidatorResult result = validator.validate(jwt(ACME_ISSUER, "acme-portal"));
        assertThat(result.hasErrors()).isFalse();
    }

    @Test
    @DisplayName("Rejects same-tenant token issued to an unlisted client (ADR-0011)")
    void rejectsUnlistedSameTenantClient() {
        OAuth2TokenValidatorResult result = validator.validate(jwt(ACME_ISSUER, "reports-worker"));
        assertThat(result.hasErrors()).isTrue();
    }

    @Test
    @DisplayName("Rejects token from another tenant issuer even with matching azp (I6)")
    void rejectsOtherTenantIssuer() {
        OAuth2TokenValidatorResult result = validator.validate(jwt("http://localhost:8180/realms/beta", "acme-portal"));
        assertThat(result.hasErrors()).isTrue();
    }

    private static Jwt jwt(String issuer, String azp) {
        return Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .issuer(issuer)
                .subject("user-1")
                .claim("azp", azp)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
    }
}
