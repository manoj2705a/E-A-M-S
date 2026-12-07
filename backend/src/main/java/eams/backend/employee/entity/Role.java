package eams.backend.employee.entity;

/**
 * Defines authorization roles assigned to {@link Employee} accounts.
 */
public enum Role {

    EMPLOYEE,
    HR;

    /**
     * Returns the Spring Security authority name (prefixed with {@code ROLE_}).
     */
    public String asAuthority() {
        return "ROLE_" + name();
    }
}
