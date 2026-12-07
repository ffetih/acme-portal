package io.tech.siose.acme.portal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.endpoint.RestClientAuthorizationCodeTokenResponseClient;
import org.springframework.security.oauth2.client.oidc.web.logout.OidcClientInitiatedLogoutSuccessHandler;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;

@Configuration
@EnableWebSecurity
class SecurityConfiguration {

    @Bean
    JwtDecoder accessTokenJwtDecoder(@Value("${acme.issuer-uri}") String issuerUri) {
        return NimbusJwtDecoder.withIssuerLocation(issuerUri).build();
    }

    @Bean
    AcmeOidcUserService acmeOidcUserService(JwtDecoder accessTokenJwtDecoder) {
        return new AcmeOidcUserService(accessTokenJwtDecoder);
    }

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AcmeOidcUserService acmeOidcUserService,
            ClientRegistrationRepository clientRegistrationRepository)
            throws Exception {
        return http.authorizeHttpRequests(auth -> auth.requestMatchers("/", "/css/**", "/error", "/actuator/health")
                        .permitAll()
                        .requestMatchers("/admin/**")
                        .hasRole("portal:admin")
                        .requestMatchers("/orders/**")
                        .hasRole("orders:read")
                        .anyRequest()
                        .authenticated())
                .oauth2Login(oauth2 -> oauth2.tokenEndpoint(
                                token -> token.accessTokenResponseClient(authorizationCodeTokenResponseClient()))
                        .userInfoEndpoint(userInfo -> userInfo.oidcUserService(acmeOidcUserService)))
                .logout(logout -> logout.logoutSuccessHandler(oidcLogoutSuccessHandler(clientRegistrationRepository)))
                .build();
    }

    private static RestClientAuthorizationCodeTokenResponseClient authorizationCodeTokenResponseClient() {
        RestClientAuthorizationCodeTokenResponseClient client = new RestClientAuthorizationCodeTokenResponseClient();
        client.setRestClient(Http11RestClients.oauth2TokenRestClient());
        return client;
    }

    private static LogoutSuccessHandler oidcLogoutSuccessHandler(
            ClientRegistrationRepository clientRegistrationRepository) {
        OidcClientInitiatedLogoutSuccessHandler handler =
                new OidcClientInitiatedLogoutSuccessHandler(clientRegistrationRepository);
        handler.setPostLogoutRedirectUri("{baseUrl}/");
        return handler;
    }
}
