package io.tech.siose.acme.portal;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.web.WebProperties;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.autoconfigure.error.DefaultErrorViewResolver;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The portal's own 403 page instead of Spring Boot's Whitelabel page.
 *
 * <p>MockMvc doesn't forward a {@code sendError(403)} to {@code /error} the way the servlet
 * container does, so the test calls {@code /error} with the attributes the container sets.
 *
 * <p>The resolver that finds {@code templates/error/403.html} is registered only when a
 * {@code DispatcherServlet} bean exists. The application has one; the {@code @WebMvcTest} slice
 * doesn't (MockMvc builds its own), so without {@link ErrorViewResolverConfig} the test would see
 * the Whitelabel page whatever the template says.
 */
@WebMvcTest(PortalController.class)
@Import({
    SecurityConfiguration.class,
    PortalControllerTest.TestOAuth2Config.class,
    ErrorPageTest.ErrorViewResolverConfig.class
})
@DisplayName("Error pages")
class ErrorPageTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder accessTokenJwtDecoder;

    @Test
    @DisplayName("A 403 renders the portal's page with the refused path and a way to see your roles")
    void forbiddenRendersThePortalsOwnPage() throws Exception {
        mockMvc.perform(get("/error")
                        .accept(MediaType.TEXT_HTML)
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/admin/users")
                        .with(oidcLogin()
                                .authorities(
                                        new SimpleGrantedAuthority("OIDC_USER"),
                                        new SimpleGrantedAuthority("ROLE_orders:read"))))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("You don't have access to this page")))
                .andExpect(content().string(containsString("/admin/users")))
                .andExpect(content().string(containsString("href=\"/me\"")))
                .andExpect(content().string(not(containsString("Whitelabel"))));
    }

    /** The application's error view resolver, as ErrorMvcAutoConfiguration builds it. */
    @TestConfiguration
    static class ErrorViewResolverConfig {

        @Bean
        DefaultErrorViewResolver conventionErrorViewResolver(
                ApplicationContext applicationContext, WebProperties webProperties) {
            return new DefaultErrorViewResolver(applicationContext, webProperties.getResources());
        }
    }
}
