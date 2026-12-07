package eams.backend.hr.controller;

import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.hr.dto.HrDashboardResponse;
import eams.backend.hr.service.HrDashboardService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing HR-only dashboard endpoints.
 */
@RestController
@RequestMapping("/api/hr")
public class HrDashboardController {

    private final HrDashboardService hrDashboardService;

    public HrDashboardController(HrDashboardService hrDashboardService) {
        this.hrDashboardService = hrDashboardService;
    }

    /**
     * Retrieves HR dashboard statistics for employee accounts and today's IST attendance punches.
     */
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('HR')")
    public ResponseEntity<HrDashboardResponse> getDashboard(
            @AuthenticationPrincipal EmployeeUserDetails principal) {
        if (principal == null || principal.getEmployeeId() == null || principal.getEmployeeId().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized");
        }
        return ResponseEntity.ok(hrDashboardService.getDashboardSummary());
    }
}
