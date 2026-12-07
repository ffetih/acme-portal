package io.tech.siose.acme.portal;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PortalController.class)
@Import({SecurityConfiguration.class, PortalControllerTest.TestOAuth2Config.class})
@DisplayName("PortalController login, /me claims/roles, and OIDC logout")
class PortalControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder accessTokenJwtDecoder;

    @Test
    @DisplayName("Home page renders Sign in link for anonymous visitors")
    void homePageIsPublicForAnonymousVisitors() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Acme Corp Portal")))
                .andExpect(content().string(containsString("/oauth2/authorization/acme")));
    }

    @Test
    @DisplayName("/me redirects unauthenticated users to OAuth2 login")
    void meRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/me"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/oauth2/authorization/acme")));
    }

    @Test
    @DisplayName("/me displays authenticated user's claims and tenant roles")
    void meDisplaysClaimsAndRoles() throws Exception {
        mockMvc.perform(get("/me")
                        .with(oidcLogin()
                                .idToken(token -> token.subject("user-42")
                                        .claim("preferred_username", "alice")
                                        .claim("email", "alice@acme.example")
                                        .issuer("http://localhost:8180/realms/acme"))
                                .authorities(
                                        new SimpleGrantedAuthority("OIDC_USER"),
                                        new SimpleGrantedAuthority("ROLE_orders:read"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("alice")))
                .andExpect(content().string(containsString("alice@acme.example")))
                .andExpect(content().string(containsString("orders:read")));
    }

    @Test
    @DisplayName("POST /logout triggers RP-initiated OIDC logout with post_logout_redirect_uri")
    void logoutRedirectsToOidcEndSessionEndpoint() throws Exception {
        mockMvc.perform(post("/logout")
                        .with(csrf())
                        .with(oidcLogin()
                                .clientRegistration(TestOAuth2Config.acmeRegistration())
                                .idToken(token -> token.subject("user-42").claim("preferred_username", "alice"))))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string(
                                "Location",
                                containsString("http://localhost:8180/realms/acme/protocol/openid-connect/logout")));
    }

    @TestConfiguration
    static class TestOAuth2Config {

        static ClientRegistration acmeRegistration() {
            return ClientRegistration.withRegistrationId("acme")
                    .clientId("acme-portal")
                    .clientSecret("test-secret")
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                    .scope("openid", "profile", "email")
                    .authorizationUri("http://localhost:8180/realms/acme/protocol/openid-connect/auth")
                    .tokenUri("http://localhost:8180/realms/acme/protocol/openid-connect/token")
                    .jwkSetUri("http://localhost:8180/realms/acme/protocol/openid-connect/certs")
                    .providerConfigurationMetadata(Map.of(
                            "end_session_endpoint", "http://localhost:8180/realms/acme/protocol/openid-connect/logout"))
                    .userNameAttributeName("preferred_username")
                    .build();
        }

        @Bean
        ClientRegistrationRepository clientRegistrationRepository() {
            return new InMemoryClientRegistrationRepository(acmeRegistration());
        }
    }
}
