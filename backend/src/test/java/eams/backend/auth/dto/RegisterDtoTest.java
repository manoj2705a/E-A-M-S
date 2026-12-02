package eams.backend.auth.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterDtoTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDownValidator() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    private RegisterRequest validRequest() {
        return new RegisterRequest(
                "Sample Employee",
                "EMP-REG-001",
                "sample.register@example.test",
                "+15550100200",
                "Engineering",
                "StrongPass#2026"
        );
    }

    @Test
    void shouldPassValidationForValidRegisterRequest() {
        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(validRequest());
        assertThat(violations).isEmpty();
    }

    @Test
    void shouldTrimAndLowercaseEmailBeforeValidationWhileRejectingInvalidPaddedEmails() {
        RegisterRequest paddedValid = new RegisterRequest(
                "Sample Employee",
                "EMP-REG-001",
                "  New.Sample@Example.Test ",
                "+15550100200",
                "Engineering",
                "StrongPass#2026"
        );
        assertThat(paddedValid.email()).isEqualTo("new.sample@example.test");
        assertThat(paddedValid.password()).isEqualTo("StrongPass#2026");
        assertThat(validator.validate(paddedValid)).isEmpty();

        for (String badPaddedEmail : new String[]{"  invalid-email  ", "   ", null}) {
            RegisterRequest invalid = new RegisterRequest(
                    "Sample Employee",
                    "EMP-REG-001",
                    badPaddedEmail,
                    "+15550100200",
                    "Engineering",
                    "StrongPass#2026"
            );
            assertThat(validator.validate(invalid))
                    .extracting(v -> v.getPropertyPath().toString())
                    .contains("email");
        }
    }

    @Test
    void shouldRejectBlankMandatoryFields() {
        RegisterRequest blankAll = new RegisterRequest(" ", " ", " ", " ", " ", " ");

        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(blankAll);

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("employeeName", "employeeId", "email", "phoneNumber", "department", "password");
    }

    @Test
    void shouldRejectInvalidEmailPhoneAndEmployeeIdFormats() {
        RegisterRequest badEmail = new RegisterRequest(
                "Sample Employee", "EMP-001", "invalid-email", "+15550100200", "IT", "StrongPass#2026");
        RegisterRequest badPhone = new RegisterRequest(
                "Sample Employee", "EMP-001", "sample@example.test", "123-abc", "IT", "StrongPass#2026");
        RegisterRequest badEmployeeId = new RegisterRequest(
                "Sample Employee", "EMP 001!", "sample@example.test", "+15550100200", "IT", "StrongPass#2026");

        assertThat(validator.validate(badEmail))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("email");
        assertThat(validator.validate(badPhone))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("phoneNumber");
        assertThat(validator.validate(badEmployeeId))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("employeeId");
    }

    @Test
    void shouldRejectWeakPasswords() {
        String[] weakPasswords = {
                "Short#1",          // < 8 chars
                "nouppercase#1",    // no uppercase
                "NOLOWERCASE#1",    // no lowercase
                "NoDigitPass#",     // no digit
                "NoSpecial123",     // no special char
                "Space Pass#1",     // contains whitespace
                "A".repeat(70) + "a1#" // > 72 chars
        };

        for (String weakPassword : weakPasswords) {
            RegisterRequest request = new RegisterRequest(
                    "Sample Employee",
                    "EMP-REG-001",
                    "sample.register@example.test",
                    "+15550100200",
                    "Engineering",
                    weakPassword
            );
            assertThat(validator.validate(request))
                    .extracting(v -> v.getPropertyPath().toString())
                    .contains("password");
        }
    }

    @Test
    void shouldOmitPasswordWhenSerializingAndRedactAllFieldsInToString() {
        RegisterRequest request = validRequest();

        String rendered = request.toString();
        assertThat(rendered).contains("[PROTECTED]");
        assertThat(rendered).doesNotContain("Sample Employee");
        assertThat(rendered).doesNotContain("EMP-REG-001");
        assertThat(rendered).doesNotContain("sample.register@example.test");
        assertThat(rendered).doesNotContain("+15550100200");
        assertThat(rendered).doesNotContain("Engineering");
        assertThat(rendered).doesNotContain("StrongPass#2026");

        String serialized = jsonMapper.writeValueAsString(request);
        JsonNode tree = jsonMapper.readTree(serialized);
        assertThat(tree.has("password")).isFalse();
        assertThat(serialized).doesNotContain("StrongPass#2026");
    }

    @Test
    void shouldSerializeRegisterResponseWithExpectedSafeFields() {
        RegisterResponse response = RegisterResponse.registeredSuccessfully();
        String json = jsonMapper.writeValueAsString(response);
        JsonNode tree = jsonMapper.readTree(json);

        assertThat(tree.get("success").asBoolean()).isTrue();
        assertThat(tree.get("message").asString()).isEqualTo("Employee registered successfully");
        assertThat(tree.has("password")).isFalse();
    }
}
