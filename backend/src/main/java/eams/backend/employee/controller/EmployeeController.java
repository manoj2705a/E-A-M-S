package eams.backend.employee.controller;

import eams.backend.auth.security.EmployeeUserDetails;
import eams.backend.employee.dto.EmployeeResponse;
import eams.backend.employee.service.EmployeeService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing employee-scoped endpoints.
 */
@RestController
@RequestMapping("/api/employees")
public class EmployeeController {

    private final EmployeeService employeeService;

    public EmployeeController(EmployeeService employeeService) {
        this.employeeService = employeeService;
    }

    @GetMapping("/profile")
    public ResponseEntity<EmployeeResponse> getProfile(
            @AuthenticationPrincipal EmployeeUserDetails principal) {
        if (principal == null || principal.getEmployeeId() == null || principal.getEmployeeId().isBlank()) {
            throw new AuthenticationCredentialsNotFoundException("Unauthorized");
        }
        return ResponseEntity.ok(employeeService.getProfile(principal.getEmployeeId()));
    }
}
