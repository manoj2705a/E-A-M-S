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

import eams.backend.employee.dto.CreateEmployeeRequest;
import eams.backend.employee.dto.EmployeeListResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import java.util.List;
import eams.backend.employee.dto.UpdateEmployeeRequest;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import eams.backend.employee.dto.UpdateEmployeeStatusRequest;
import org.springframework.web.bind.annotation.PatchMapping;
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
    @GetMapping
    public ResponseEntity<List<EmployeeListResponse>> getAllEmployees() {
        return ResponseEntity.ok(employeeService.getAllEmployees());
    }
    @PostMapping
    public ResponseEntity<EmployeeListResponse> createEmployee(
            @Valid @RequestBody CreateEmployeeRequest request) {

        EmployeeListResponse response = employeeService.createEmployee(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
    @PutMapping("/{employeeId}")
    public ResponseEntity<EmployeeListResponse> updateEmployee(
            @PathVariable String employeeId,
            @Valid @RequestBody UpdateEmployeeRequest request) {

        EmployeeListResponse response =
                employeeService.updateEmployee(employeeId, request);

        return ResponseEntity.ok(response);
    }
    @PatchMapping("/{employeeId}/status")
    public ResponseEntity<EmployeeListResponse> updateEmployeeStatus(
            @PathVariable String employeeId,
            @Valid @RequestBody UpdateEmployeeStatusRequest request) {

        EmployeeListResponse response =
                employeeService.updateEmployeeStatus(employeeId, request);

        return ResponseEntity.ok(response);
    }
}
