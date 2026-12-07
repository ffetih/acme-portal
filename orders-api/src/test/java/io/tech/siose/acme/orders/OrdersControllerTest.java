package io.tech.siose.acme.orders;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrdersController.class)
@Import(OrdersSecurityConfiguration.class)
@DisplayName("OrdersController enforces authentication and ROLE_orders:read")
class OrdersControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    @DisplayName("Unauthenticated request to /v1/orders returns 401")
    void unauthenticatedReturns401() throws Exception {
        mockMvc.perform(get("/v1/orders")).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("JWT without orders:read role returns 403 Forbidden")
    void missingOrdersReadRoleReturns403() throws Exception {
        mockMvc.perform(get("/v1/orders")
                        .with(jwt().jwt(token ->
                                token.claim("preferred_username", "bob").claim("azp", "acme-portal"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("JWT with orders:read role returns 200 with sample orders")
    void ordersReadRoleReturns200WithOrders() throws Exception {
        mockMvc.perform(get("/v1/orders")
                        .with(jwt().jwt(token -> token.claim("preferred_username", "alice")
                                        .claim("azp", "acme-portal")
                                        .claim("realm_access", Map.of("roles", List.of("orders:read"))))
                                .authorities(new SimpleGrantedAuthority("ROLE_orders:read"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedBy").value("alice"))
                .andExpect(jsonPath("$.authorizedParty").value("acme-portal"))
                .andExpect(jsonPath("$.orders.length()").value(3));
    }
}
