package io.tech.siose.acme.portal;

import io.tech.siose.acme.portal.OrdersApiClient.OrdersApiException;
import io.tech.siose.acme.portal.OrdersApiClient.OrdersResponse;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class OrdersPageController {

    private final OrdersApiClient ordersApiClient;
    private final OAuth2AuthorizedClientService authorizedClientService;

    OrdersPageController(OrdersApiClient ordersApiClient, OAuth2AuthorizedClientService authorizedClientService) {
        this.ordersApiClient = ordersApiClient;
        this.authorizedClientService = authorizedClientService;
    }

    @GetMapping("/orders")
    String orders(Authentication authentication, Model model) {
        OAuth2AuthorizedClient authorizedClient =
                authorizedClientService.loadAuthorizedClient("acme", authentication.getName());
        if (authorizedClient == null || authorizedClient.getAccessToken() == null) {
            model.addAttribute("error", "No active OAuth2 access token found. Please sign in again.");
            model.addAttribute("orders", List.of());
            return "orders";
        }
        try {
            OrdersResponse response =
                    ordersApiClient.listOrders(authorizedClient.getAccessToken().getTokenValue());
            model.addAttribute("requestedBy", response.requestedBy());
            model.addAttribute("authorizedParty", response.authorizedParty());
            model.addAttribute("orders", response.orders());
        } catch (OrdersApiException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("orders", List.of());
        }
        return "orders";
    }
}
