package io.tech.siose.acme.portal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Calls {@code acme-orders-api} forwarding the signed-in user's OAuth2 access token.
 */
@Component
class OrdersApiClient {

    private final RestClient restClient;

    OrdersApiClient(@Value("${acme.orders-api-base-url}") String ordersApiBaseUrl) {
        this.restClient = RestClient.builder().baseUrl(ordersApiBaseUrl).build();
    }

    OrdersResponse listOrders(String userAccessToken) {
        try {
            OrdersResponse response = restClient
                    .get()
                    .uri("/v1/orders")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + userAccessToken)
                    .retrieve()
                    .body(OrdersResponse.class);
            if (response == null) {
                throw new OrdersApiException("Orders API returned an empty response", null);
            }
            return response;
        } catch (RestClientException ex) {
            throw new OrdersApiException("Could not reach orders-api (" + ex.getMessage() + ")", ex);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrdersResponse(String requestedBy, String authorizedParty, List<OrderSummary> orders) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OrderSummary(String id, String customer, String total, String status) {}

    static class OrdersApiException extends RuntimeException {
        OrdersApiException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
