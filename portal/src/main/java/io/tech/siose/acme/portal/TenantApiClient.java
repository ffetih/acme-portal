package io.tech.siose.acme.portal;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import java.util.Objects;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * HTTP client for the {@code identity-provider} Tenant Management API. Authentication is handled
 * transparently by the {@code acme-management} OAuth2 {@code client_credentials} interceptor.
 */
class TenantApiClient {

    private final RestClient restClient;

    TenantApiClient(RestClient restClient) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
    }

    List<TenantUser> listUsers() {
        try {
            UserListResponse response =
                    restClient.get().uri("/users").retrieve().body(UserListResponse.class);
            return response == null || response.users() == null ? List.of() : response.users();
        } catch (RestClientResponseException ex) {
            throw toApiException("Failed to list users", ex);
        }
    }

    List<TenantRole> listRoles() {
        try {
            RoleListResponse response =
                    restClient.get().uri("/roles").retrieve().body(RoleListResponse.class);
            return response == null || response.roles() == null ? List.of() : response.roles();
        } catch (RestClientResponseException ex) {
            throw toApiException("Failed to list roles", ex);
        }
    }

    List<TenantRole> listUserRoles(String userId) {
        try {
            RoleListResponse response = restClient
                    .get()
                    .uri("/users/{userId}/roles", userId)
                    .retrieve()
                    .body(RoleListResponse.class);
            return response == null || response.roles() == null ? List.of() : response.roles();
        } catch (RestClientResponseException ex) {
            throw toApiException("Failed to list roles for user", ex);
        }
    }

    TenantUser createUser(String username, String email, String firstName, String lastName, String temporaryPassword) {
        try {
            return restClient
                    .post()
                    .uri("/users")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new CreateUserRequest(username, email, firstName, lastName, temporaryPassword))
                    .retrieve()
                    .body(TenantUser.class);
        } catch (RestClientResponseException ex) {
            throw toApiException("Failed to create user", ex);
        }
    }

    void assignRole(String userId, String roleName) {
        try {
            restClient
                    .put()
                    .uri("/users/{userId}/roles/{roleName}", userId, roleName)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw toApiException("Failed to assign role '" + roleName + "'", ex);
        }
    }

    void unassignRole(String userId, String roleName) {
        try {
            restClient
                    .delete()
                    .uri("/users/{userId}/roles/{roleName}", userId, roleName)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw toApiException("Failed to remove role '" + roleName + "'", ex);
        }
    }

    private static TenantApiException toApiException(String fallback, RestClientResponseException ex) {
        try {
            ProblemDetail problem = ex.getResponseBodyAs(ProblemDetail.class);
            if (problem != null
                    && problem.getDetail() != null
                    && !problem.getDetail().isBlank()) {
                return new TenantApiException(problem.getDetail(), ex);
            }
        } catch (RuntimeException ignored) {
            // Fall through to status-based message
        }
        return new TenantApiException(fallback + " (HTTP " + ex.getStatusCode().value() + ")", ex);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UserListResponse(List<TenantUser> users) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TenantUser(
            String id,
            String username,
            String email,
            String firstName,
            String lastName,
            boolean enabled,
            boolean passwordChangeRequired) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RoleListResponse(List<TenantRole> roles) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TenantRole(String name, String description) {}

    private record CreateUserRequest(
            String username, String email, String firstName, String lastName, String temporaryPassword) {}
}
