package io.tech.siose.acme.portal;

import java.util.List;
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
        model.addAttribute("isAdmin", isAdmin(authentication));
        if (user != null) {
            model.addAttribute("username", displayUsername(user));
        }
        return "index";
    }

    @GetMapping("/me")
    String me(@AuthenticationPrincipal OidcUser user, Authentication authentication, Model model) {
        List<String> roles = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(authority -> authority.startsWith(AcmeOidcUserService.ROLE_PREFIX))
                .map(authority -> authority.substring(AcmeOidcUserService.ROLE_PREFIX.length()))
                .sorted()
                .toList();

        model.addAttribute("username", displayUsername(user));
        model.addAttribute("email", user.getEmail() != null ? user.getEmail() : "");
        model.addAttribute("subject", user.getSubject());
        model.addAttribute("issuer", user.getIssuer() != null ? user.getIssuer().toString() : "");
        model.addAttribute("roles", roles);
        model.addAttribute("isAdmin", isAdmin(authentication));
        return "me";
    }

    private static boolean isAdmin(Authentication authentication) {
        if (authentication == null) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_portal:admin"::equals);
    }

    private static String displayUsername(OidcUser user) {
        String preferred = user.getPreferredUsername();
        return preferred != null && !preferred.isBlank() ? preferred : user.getName();
    }
}
