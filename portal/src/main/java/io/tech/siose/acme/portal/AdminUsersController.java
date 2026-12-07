package io.tech.siose.acme.portal;

import io.tech.siose.acme.portal.TenantApiClient.TenantRole;
import io.tech.siose.acme.portal.TenantApiClient.TenantUser;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/admin/users")
class AdminUsersController {

    private final TenantApiClient tenantApiClient;

    AdminUsersController(TenantApiClient tenantApiClient) {
        this.tenantApiClient = tenantApiClient;
    }

    @GetMapping
    String listUsers(Model model) {
        List<TenantRole> allRoles = tenantApiClient.listRoles();
        List<UserWithRoles> users = tenantApiClient.listUsers().stream()
                .map(user -> new UserWithRoles(
                        user,
                        tenantApiClient.listUserRoles(user.id()).stream()
                                .map(TenantRole::name)
                                .sorted()
                                .toList()))
                .toList();

        model.addAttribute("users", users);
        model.addAttribute("roles", allRoles);
        return "admin-users";
    }

    @PostMapping
    String createUser(
            @RequestParam String username,
            @RequestParam String email,
            @RequestParam(defaultValue = "") String firstName,
            @RequestParam(defaultValue = "") String lastName,
            @RequestParam String temporaryPassword,
            RedirectAttributes redirectAttributes) {
        try {
            tenantApiClient.createUser(username, email, firstName, lastName, temporaryPassword);
            redirectAttributes.addFlashAttribute("success", "Created user '" + username + "'.");
        } catch (TenantApiException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{userId}/roles")
    String assignRole(
            @PathVariable String userId, @RequestParam String roleName, RedirectAttributes redirectAttributes) {
        try {
            tenantApiClient.assignRole(userId, roleName);
            redirectAttributes.addFlashAttribute("success", "Assigned role '" + roleName + "'.");
        } catch (TenantApiException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/{userId}/roles/{roleName}/remove")
    String removeRole(
            @PathVariable String userId, @PathVariable String roleName, RedirectAttributes redirectAttributes) {
        try {
            tenantApiClient.unassignRole(userId, roleName);
            redirectAttributes.addFlashAttribute("success", "Removed role '" + roleName + "'.");
        } catch (TenantApiException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/admin/users";
    }

    record UserWithRoles(TenantUser user, List<String> assignedRoles) {}
}
