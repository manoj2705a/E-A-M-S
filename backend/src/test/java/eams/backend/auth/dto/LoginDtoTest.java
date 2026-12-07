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

import eams.backend.employee.entity.Role;

class LoginDtoTest {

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

    @Test
    void shouldPassValidationForValidLoginRequest() {
        LoginRequest request = new LoginRequest("sample.employee@example.test", "SampleSecret#2026");

        Set<ConstraintViolation<LoginRequest>> violations = validator.validate(request);

        assertThat(violations).isEmpty();
    }

    @Test
    void shouldRejectInvalidEmailFormats() {
        LoginRequest missingAt = new LoginRequest("invalid-email.example.test", "SampleSecret#2026");
        LoginRequest trailingDot = new LoginRequest("sample@", "SampleSecret#2026");

        assertThat(validator.validate(missingAt))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("email");
        assertThat(validator.validate(trailingDot))
                .extracting(v -> v.getPropertyPath().toString())
                .contains("email");
    }

    @Test
    void shouldRejectNullEmptyAndWhitespaceOnlyEmailAndPassword() {
        String[] invalidValues = {null, "", "   "};

        for (String invalidEmail : invalidValues) {
            LoginRequest request = new LoginRequest(invalidEmail, "SampleSecret#2026");
            assertThat(validator.validate(request))
                    .extracting(v -> v.getPropertyPath().toString())
                    .contains("email");
        }

        for (String invalidPassword : invalidValues) {
            LoginRequest request = new LoginRequest("sample.employee@example.test", invalidPassword);
            assertThat(validator.validate(request))
                    .extracting(v -> v.getPropertyPath().toString())
                    .contains("password");
        }
    }

    @Test
    void shouldEnforceEmailMaxLengthOf150Characters() {
        String validDomain = "@" + "d".repeat(50) + "." + "e".repeat(35) + ".example.test"; // 100 chars
        String maxValidEmail = "a".repeat(50) + validDomain; // 150 chars, local part <= 64
        String overLimitEmail = "a".repeat(51) + validDomain; // 151 chars, local part <= 64

        LoginRequest maxValid = new LoginRequest(maxValidEmail, "SampleSecret#2026");
        LoginRequest overLimit = new LoginRequest(overLimitEmail, "SampleSecret#2026");

        assertThat(maxValidEmail).hasSize(150);
        assertThat(overLimitEmail).hasSize(151);
        assertThat(validator.validate(maxValid)).isEmpty();
        assertThat(validator.validate(overLimit))
                .extracting(ConstraintViolation::getMessage)
                .contains("Email must not exceed 150 characters");
    }

    @Test
    void shouldOmitPasswordWhenSerializingLoginRequestAndDeserializeSafely() {
        String rawJson = "{\"email\":\"sample.employee@example.test\",\"password\":\"SampleSecret#2026\"}";
        LoginRequest deserialized = jsonMapper.readValue(rawJson, LoginRequest.class);

        assertThat(deserialized.email()).isEqualTo("sample.employee@example.test");
        assertThat(deserialized.password()).isEqualTo("SampleSecret#2026");

        String serialized = jsonMapper.writeValueAsString(deserialized);
        JsonNode tree = jsonMapper.readTree(serialized);

        assertThat(tree.has("email")).isTrue();
        assertThat(tree.has("password")).isFalse();
        assertThat(serialized).doesNotContain("SampleSecret#2026");
    }

    @Test
    void shouldRedactEmailAndPasswordInLoginRequestToString() {
        String email = "sample.employee@example.test";
        String password = "SampleSecret#2026";
        LoginRequest request = new LoginRequest(email, password);

        String rendered = request.toString();

        assertThat(rendered).contains("[PROTECTED]");
        assertThat(rendered).doesNotContain(email);
        assertThat(rendered).doesNotContain(password);
    }

    @Test
    void shouldSerializeSafeLoginResponseFieldsAndRedactTokenInToString() {
        String dummyToken = "eyJhbGciOiJIUzI1NiJ9.dummyPayload.dummySignature";
        LoginResponse.EmployeeSummary summary = new LoginResponse.EmployeeSummary(
                "EMP-SAMPLE-001",
                "Sample Employee",
                "sample.employee@example.test",
                "Engineering",
                Role.EMPLOYEE
        );
        LoginResponse response = LoginResponse.success(dummyToken, 3600L, summary);

        String rendered = response.toString();
        assertThat(rendered).contains("accessToken=[PROTECTED]");
        assertThat(rendered).doesNotContain(dummyToken);
        assertThat(rendered).doesNotContain("sample.employee@example.test");

        String json = jsonMapper.writeValueAsString(response);
        JsonNode tree = jsonMapper.readTree(json);

        assertThat(tree.get("success").asBoolean()).isTrue();
        assertThat(tree.get("message").asString()).isEqualTo("Login successful");
        assertThat(tree.get("accessToken").asString()).isEqualTo(dummyToken);
        assertThat(tree.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(tree.get("expiresIn").asLong()).isEqualTo(3600L);

        JsonNode employeeNode = tree.get("employee");
        assertThat(employeeNode).isNotNull();
        assertThat(employeeNode.get("employeeId").asString()).isEqualTo("EMP-SAMPLE-001");
        assertThat(employeeNode.get("employeeName").asString()).isEqualTo("Sample Employee");
        assertThat(employeeNode.get("email").asString()).isEqualTo("sample.employee@example.test");
        assertThat(employeeNode.get("department").asString()).isEqualTo("Engineering");
        assertThat(employeeNode.get("role").asString()).isEqualTo("EMPLOYEE");
        assertThat(employeeNode.has("password")).isFalse();
        assertThat(employeeNode.has("phoneNumber")).isFalse();
        assertThat(employeeNode.has("id")).isFalse();
        assertThat(tree.has("password")).isFalse();
    }
}
