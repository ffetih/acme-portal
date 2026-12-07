package io.tech.siose.acme.portal;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.tech.siose.acme.portal.OrdersApiClient.OrderSummary;
import io.tech.siose.acme.portal.OrdersApiClient.OrdersResponse;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrdersPageController.class)
@Import({SecurityConfiguration.class, PortalControllerTest.TestOAuth2Config.class})
@DisplayName("OrdersPageController enforces ROLE_orders:read and forwards user access token to orders-api")
class OrdersPageControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder accessTokenJwtDecoder;

    @MockitoBean
    private OrdersApiClient ordersApiClient;

    @MockitoBean
    private OAuth2AuthorizedClientService authorizedClientService;

    @Test
    @DisplayName("User without orders:read role receives 403 Forbidden on /orders")
    void userWithoutOrdersReadIsForbidden() throws Exception {
        mockMvc.perform(get("/orders").with(oidcLogin().authorities(new SimpleGrantedAuthority("OIDC_USER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("User with orders:read role sees orders fetched from orders-api")
    void userWithOrdersReadSeesOrders() throws Exception {
        OAuth2AccessToken token = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "user-access-token",
                Instant.now(),
                Instant.now().plusSeconds(300));
        OAuth2AuthorizedClient client =
                new OAuth2AuthorizedClient(PortalControllerTest.TestOAuth2Config.acmeRegistration(), "alice", token);
        when(authorizedClientService.loadAuthorizedClient(eq("acme"), anyString()))
                .thenReturn(client);
        when(ordersApiClient.listOrders("user-access-token"))
                .thenReturn(new OrdersResponse(
                        "alice",
                        "acme-portal",
                        List.of(new OrderSummary("ORD-1001", "Globex Industrial", "$4,250.00", "PAID"))));

        mockMvc.perform(get("/orders")
                        .with(oidcLogin()
                                .authorities(
                                        new SimpleGrantedAuthority("OIDC_USER"),
                                        new SimpleGrantedAuthority("ROLE_orders:read"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("ORD-1001")))
                .andExpect(content().string(containsString("Globex Industrial")));
    }
}
