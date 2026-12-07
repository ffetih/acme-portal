package io.tech.siose.acme.portal;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.tech.siose.acme.portal.TenantApiClient.TenantRole;
import io.tech.siose.acme.portal.TenantApiClient.TenantUser;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AdminUsersController.class)
@Import({SecurityConfiguration.class, PortalControllerTest.TestOAuth2Config.class})
@DisplayName("AdminUsersController role protection and Tenant API delegation")
class AdminUsersControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder accessTokenJwtDecoder;

    @MockitoBean
    private TenantApiClient tenantApiClient;

    @Test
    @DisplayName("Unauthenticated request to /admin/users redirects to OAuth2 login")
    void unauthenticatedUserIsRedirectedToLogin() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/oauth2/authorization/acme")));
    }

    @Test
    @DisplayName("Non-admin user (alice without portal:admin) receives 403 Forbidden")
    void nonAdminUserIsForbidden() throws Exception {
        mockMvc.perform(get("/admin/users")
                        .with(oidcLogin()
                                .authorities(
                                        new SimpleGrantedAuthority("OIDC_USER"),
                                        new SimpleGrantedAuthority("ROLE_orders:read"))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Admin user lists users and assigned roles from Tenant API")
    void adminListsUsersAndRoles() throws Exception {
        TenantUser alice = new TenantUser("u-1", "alice", "alice@acme.example", "Alice", "Smith", true, false);
        when(tenantApiClient.listRoles())
                .thenReturn(List.of(new TenantRole("orders:read", "Read orders"), new TenantRole("portal:admin", "")));
        when(tenantApiClient.listUsers()).thenReturn(List.of(alice));
        when(tenantApiClient.listUserRoles("u-1")).thenReturn(List.of(new TenantRole("orders:read", "Read orders")));

        mockMvc.perform(get("/admin/users")
                        .with(oidcLogin()
                                .authorities(
                                        new SimpleGrantedAuthority("OIDC_USER"),
                                        new SimpleGrantedAuthority("ROLE_portal:admin"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("alice@acme.example")))
                .andExpect(content().string(containsString("orders:read")));
    }

    @Test
    @DisplayName("Admin creates user via Tenant API and redirects with success flash")
    void adminCreatesUser() throws Exception {
        mockMvc.perform(post("/admin/users")
                        .with(csrf())
                        .with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_portal:admin")))
                        .param("username", "bob")
                        .param("email", "bob@acme.example")
                        .param("firstName", "Bob")
                        .param("lastName", "Jones")
                        .param("temporaryPassword", "TempBobPass1!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("success", containsString("bob")));

        verify(tenantApiClient).createUser("bob", "bob@acme.example", "Bob", "Jones", "TempBobPass1!");
    }

    @Test
    @DisplayName("TenantApiException during user creation flashes error message instead of 500")
    void createUserConflictFlashesErrorMessage() throws Exception {
        doThrow(new TenantApiException("User 'bob' already exists", null))
                .when(tenantApiClient)
                .createUser("bob", "bob@acme.example", "", "", "TempBobPass1!");

        mockMvc.perform(post("/admin/users")
                        .with(csrf())
                        .with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_portal:admin")))
                        .param("username", "bob")
                        .param("email", "bob@acme.example")
                        .param("temporaryPassword", "TempBobPass1!"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("error", "User 'bob' already exists"));
    }

    @Test
    @DisplayName("Admin assigns and removes roles via Tenant API")
    void adminAssignsAndRemovesRoles() throws Exception {
        mockMvc.perform(post("/admin/users/u-1/roles")
                        .with(csrf())
                        .with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_portal:admin")))
                        .param("roleName", "orders:read"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"));
        verify(tenantApiClient).assignRole("u-1", "orders:read");

        mockMvc.perform(post("/admin/users/u-1/roles/orders:read/remove")
                        .with(csrf())
                        .with(oidcLogin().authorities(new SimpleGrantedAuthority("ROLE_portal:admin"))))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"));
        verify(tenantApiClient).unassignRole("u-1", "orders:read");
    }
}
