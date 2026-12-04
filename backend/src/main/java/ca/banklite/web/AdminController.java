package ca.banklite.web;

import ca.banklite.security.AuthenticatedUser;
import ca.banklite.service.AdminService;
import ca.banklite.web.dto.AccountDtos.AccountResponse;
import ca.banklite.web.dto.AccountDtos.PageResponse;
import ca.banklite.web.dto.AdminDtos.AuditLogResponse;
import ca.banklite.web.dto.AdminDtos.CustomerResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** Every route here requires ROLE_ADMIN - see SecurityConfig ("/api/admin/**"). */
@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/customers")
    @Operation(summary = "All customers with their accounts")
    public List<CustomerResponse> customers() {
        return adminService.customers();
    }

    @PostMapping("/accounts/{id}/freeze")
    @Operation(summary = "Freeze an account (blocks all money movement)")
    public AccountResponse freeze(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id,
                                  @RequestBody(required = false) Map<String, String> body) {
        return adminService.freeze(me.email(), id, body == null ? null : body.get("reason"));
    }

    @PostMapping("/accounts/{id}/unfreeze")
    public AccountResponse unfreeze(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id) {
        return adminService.unfreeze(me.email(), id);
    }

    @PostMapping("/users/{id}/unlock")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Clear a sign-in lockout")
    public void unlock(@AuthenticationPrincipal AuthenticatedUser me, @PathVariable Long id) {
        adminService.unlockUser(me.email(), id);
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "Audit log, newest first; optional action filter (e.g. LOGIN_FAILED)")
    public PageResponse<AuditLogResponse> auditLogs(@RequestParam(required = false) String action,
                                                    @RequestParam(defaultValue = "0") int page,
                                                    @RequestParam(defaultValue = "25") int size) {
        return adminService.auditLogs(action, page, size);
    }
}
