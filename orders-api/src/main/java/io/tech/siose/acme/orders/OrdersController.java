package io.tech.siose.acme.orders;

import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/v1/orders")
class OrdersController {

    private static final List<OrderSummary> SAMPLE_ORDERS = List.of(
            new OrderSummary("ORD-1001", "Globex Industrial", "$4,250.00", "PAID"),
            new OrderSummary("ORD-1002", "Initech Systems", "$1,890.00", "SHIPPED"),
            new OrderSummary("ORD-1003", "Soylent Logistics", "$7,400.00", "PENDING"));

    @GetMapping
    OrdersResponse listOrders(@AuthenticationPrincipal Jwt jwt) {
        String requestedBy = jwt.getClaimAsString("preferred_username");
        if (requestedBy == null || requestedBy.isBlank()) {
            requestedBy = jwt.getSubject();
        }
        return new OrdersResponse(requestedBy, jwt.getClaimAsString("azp"), SAMPLE_ORDERS);
    }

    record OrdersResponse(String requestedBy, String authorizedParty, List<OrderSummary> orders) {}

    record OrderSummary(String id, String customer, String total, String status) {}
}
