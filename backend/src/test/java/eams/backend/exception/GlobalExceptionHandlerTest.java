package eams.backend.exception;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.DummyExceptionController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.DummyExceptionController.class})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturn403ForAccessDeniedAndAuthorizationDeniedExceptions() throws Exception {
        mockMvc.perform(get("/api/test-exceptions/access-denied"))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"))
                .andExpect(jsonPath("$.errors").doesNotExist());

        mockMvc.perform(get("/api/test-exceptions/auth-denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void shouldReturn404ForUnknownEndpoint() throws Exception {
        mockMvc.perform(get("/api/test-exceptions/non-existent-route"))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Resource not found"));
    }

    @Test
    void shouldReturn400ForInvalidRequestParametersAndConstraintViolations() throws Exception {
        MvcResult mismatchResult = mockMvc.perform(get("/api/test-exceptions/path/not-a-number"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"))
                .andReturn();
        assertThat(mismatchResult.getResponse().getContentAsString()).doesNotContain("not-a-number");

        mockMvc.perform(get("/api/test-exceptions/required-param"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Invalid request parameters"));

        mockMvc.perform(get("/api/test-exceptions/validated-param").queryParam("count", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/test-exceptions/validated-body")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.errors.name").value("Name is required"));
    }

    @Test
    void shouldReturn400ForMissingMultipartPartAnd413ForMaxUploadSizeExceeded() throws Exception {
        mockMvc.perform(multipart("/api/test-exceptions/multipart")
                        .file(new MockMultipartFile("other", "other.txt", "text/plain", "x".getBytes(StandardCharsets.UTF_8))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Required request part is missing"));

        mockMvc.perform(get("/api/test-exceptions/max-upload"))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value("Uploaded file exceeds the maximum allowed size"));
    }

    @Test
    void shouldReturnAccurate409MessagesForDatabaseIntegrityViolationsWithoutSqlLeakage() throws Exception {
        assertConstraintConflict("uk_employees_employee_id", "Employee ID is already registered");
        assertConstraintConflict("uk_employees_email", "Email is already registered");
        assertConstraintConflict("uk_attendance_punches_employee_date_type", "Attendance punch already recorded for today.");
        assertConstraintConflict("uk_revoked_tokens_token_hash", "Token has already been revoked");
        assertConstraintConflict("fk_attendance_punches_employee", "Operation conflicts with a referenced record");
        assertConstraintConflict("uk_other_table_constraint", "Database integrity constraint violated");
    }

    private void assertConstraintConflict(String constraintName, String expectedMessage) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/test-exceptions/data-integrity")
                        .queryParam("constraint", constraintName))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(expectedMessage))
                .andReturn();

        assertThat(result.getResponse().getContentAsString())
                .doesNotContain("SQL detail", "SELECT", "INSERT", constraintName);
    }

    @RestController
    @Validated
    @RequestMapping("/api/test-exceptions")
    static class DummyExceptionController {

        @GetMapping("/access-denied")
        public void accessDenied() {
            throw new AccessDeniedException("Forbidden internal detail");
        }

        @GetMapping("/auth-denied")
        public void authDenied() {
            throw new AuthorizationDeniedException("Forbidden internal detail");
        }

        @GetMapping("/path/{id}")
        public String path(@PathVariable("id") Long id) {
            return String.valueOf(id);
        }

        @GetMapping("/required-param")
        public String requiredParam(@RequestParam("code") String code) {
            return code;
        }

        @GetMapping("/validated-param")
        public String validatedParam(@RequestParam("count") @Min(1) int count) {
            return String.valueOf(count);
        }

        @PostMapping("/validated-body")
        public String validatedBody(@Valid @RequestBody DummyBody body) {
            return body.name();
        }

        @PostMapping("/multipart")
        public String multipartUpload(@RequestPart("photo") MultipartFile photo) {
            return photo.getOriginalFilename();
        }

        @GetMapping("/max-upload")
        public void maxUpload() {
            throw new MaxUploadSizeExceededException(5_242_880L);
        }

        @GetMapping("/data-integrity")
        public void dataIntegrity(@RequestParam("constraint") String constraint) {
            ConstraintViolationException cve = new ConstraintViolationException(
                    "SQL detail leaked here",
                    new SQLException("SQL detail leaked here"),
                    "PUBLIC." + constraint
            );
            throw new DataIntegrityViolationException("SQL detail leaked here", cve);
        }
    }

    record DummyBody(@NotBlank(message = "Name is required") String name) {
    }
}
