package io.tech.siose.acme.portal;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
class PortalController {

    @GetMapping("/")
    String index(@AuthenticationPrincipal OidcUser user, Authentication authentication, Model model) {
        model.addAttribute("authenticated", user != null);
        model.addAttribute("isAdmin", hasRole(authentication, "ROLE_portal:admin"));
        model.addAttribute("canReadOrders", hasRole(authentication, "ROLE_orders:read"));
        if (user != null) {
            model.addAttribute("username", displayUsername(user));
        }
        return "index";
    }

    @GetMapping("/me")
    String me(@AuthenticationPrincipal OidcUser user, Authentication authentication, Model model) {
        Map<Boolean, List<String>> rolesByKind = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(AcmeOidcUserService.ROLE_PREFIX))
                .map(authority -> authority.substring(AcmeOidcUserService.ROLE_PREFIX.length()))
                .sorted()
                .collect(Collectors.partitioningBy(PortalController::isBuiltInRole));

        model.addAttribute("username", displayUsername(user));
        model.addAttribute("email", user.getEmail() != null ? user.getEmail() : "");
        model.addAttribute("subject", user.getSubject());
        model.addAttribute("issuer", user.getIssuer() != null ? user.getIssuer().toString() : "");
        model.addAttribute("roles", rolesByKind.get(false));
        model.addAttribute("builtInRoles", rolesByKind.get(true));
        model.addAttribute("isAdmin", hasRole(authentication, "ROLE_portal:admin"));
        model.addAttribute("canReadOrders", hasRole(authentication, "ROLE_orders:read"));
        return "me";
    }

    /**
     * Roles the identity engine gives every user, not ones the tenant defined: the names
     * identity-provider reserves (ADR-0008, {@code RoleName}). They are in the access token, and so
     * in the authorities, but no page asks for them.
     */
    static boolean isBuiltInRole(String role) {
        return BUILT_IN_ROLES.contains(role) || role.startsWith(BUILT_IN_ROLE_PREFIX);
    }

    private static final Set<String> BUILT_IN_ROLES = Set.of("offline_access", "uma_authorization");
    private static final String BUILT_IN_ROLE_PREFIX = "default-roles-";

    private static boolean hasRole(Authentication authentication, String authority) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(authority::equals);
    }

    private static String displayUsername(OidcUser user) {
        String preferred = user.getPreferredUsername();
        return preferred != null && !preferred.isBlank() ? preferred : user.getName();
    }
}
