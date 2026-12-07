package eams.backend.attendance.dto;

import eams.backend.attendance.entity.PunchType;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class AttendancePunchRequestTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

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

    @ParameterizedTest
    @EnumSource(PunchType.class)
    void shouldPassValidationForAllPunchTypesWithValidCoordinatesAndPhoto(PunchType punchType) {
        AttendancePunchRequest request = new AttendancePunchRequest(
                punchType,
                12.9716,
                77.5946,
                samplePhoto()
        );

        Set<ConstraintViolation<AttendancePunchRequest>> violations = validator.validate(request);

        assertThat(violations).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "-90.0, -180.0",
            "90.0, 180.0",
            "-90.0, 180.0",
            "90.0, -180.0",
            "0.0, 0.0"
    })
    void shouldAcceptCoordinateBoundaryValues(double latitude, double longitude) {
        AttendancePunchRequest request = new AttendancePunchRequest(
                PunchType.MORNING,
                latitude,
                longitude,
                samplePhoto()
        );

        Set<ConstraintViolation<AttendancePunchRequest>> violations = validator.validate(request);

        assertThat(violations).isEmpty();
    }

    @Test
    void shouldRejectNullRequiredFields() {
        AttendancePunchRequest nullPunchType = new AttendancePunchRequest(null, 12.9716, 77.5946, samplePhoto());
        AttendancePunchRequest nullLatitude = new AttendancePunchRequest(PunchType.LUNCH, null, 77.5946, samplePhoto());
        AttendancePunchRequest nullLongitude = new AttendancePunchRequest(PunchType.LUNCH_END, 12.9716, null, samplePhoto());
        AttendancePunchRequest nullPhoto = new AttendancePunchRequest(PunchType.EVENING, 12.9716, 77.5946, null);

        assertThat(validator.validate(nullPunchType))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("punchType");
        assertThat(validator.validate(nullLatitude))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("latitude");
        assertThat(validator.validate(nullLongitude))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("longitude");
        assertThat(validator.validate(nullPhoto))
                .extracting(v -> v.getPropertyPath().toString())
                .containsExactly("photo");
    }

    @ParameterizedTest
    @ValueSource(doubles = {-90.0001, 90.0001, -120.0, 120.0})
    void shouldRejectOutOfRangeLatitude(double outOfRangeLatitude) {
        AttendancePunchRequest request = new AttendancePunchRequest(
                PunchType.MORNING,
                outOfRangeLatitude,
                77.5946,
                samplePhoto()
        );

        Set<ConstraintViolation<AttendancePunchRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("latitude");
    }

    @ParameterizedTest
    @ValueSource(doubles = {-180.0001, 180.0001, -200.0, 200.0})
    void shouldRejectOutOfRangeLongitude(double outOfRangeLongitude) {
        AttendancePunchRequest request = new AttendancePunchRequest(
                PunchType.MORNING,
                12.9716,
                outOfRangeLongitude,
                samplePhoto()
        );

        Set<ConstraintViolation<AttendancePunchRequest>> violations = validator.validate(request);

        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("longitude");
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectNonFiniteLatitude(double nonFiniteLatitude) {
        AttendancePunchRequest request = new AttendancePunchRequest(
                PunchType.MORNING,
                nonFiniteLatitude,
                77.5946,
                samplePhoto()
        );

        Set<ConstraintViolation<AttendancePunchRequest>> violations = validator.validate(request);

        assertThat(request.isLatitudeFinite()).isFalse();
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("latitudeFinite");
        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("Latitude must be a finite number");
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void shouldRejectNonFiniteLongitude(double nonFiniteLongitude) {
        AttendancePunchRequest request = new AttendancePunchRequest(
                PunchType.MORNING,
                12.9716,
                nonFiniteLongitude,
                samplePhoto()
        );

        Set<ConstraintViolation<AttendancePunchRequest>> violations = validator.validate(request);

        assertThat(request.isLongitudeFinite()).isFalse();
        assertThat(violations)
                .extracting(v -> v.getPropertyPath().toString())
                .contains("longitudeFinite");
        assertThat(violations)
                .extracting(ConstraintViolation::getMessage)
                .contains("Longitude must be a finite number");
    }

    @Test
    void shouldRedactCoordinatesAndPhotoInToString() {
        MockMultipartFile photo = new MockMultipartFile(
                "photo",
                "private-selfie.png",
                "image/png",
                "sensitive-photo-content".getBytes(StandardCharsets.UTF_8)
        );
        AttendancePunchRequest request = new AttendancePunchRequest(
                PunchType.MORNING,
                12.9716,
                77.5946,
                photo
        );

        String rendered = request.toString();

        assertThat(rendered).contains("[PROTECTED]");
        assertThat(rendered).doesNotContain("12.9716", "77.5946", "private-selfie.png", "sensitive-photo-content");
    }

    private static MockMultipartFile samplePhoto() {
        return new MockMultipartFile(
                "photo",
                "punch.png",
                "image/png",
                "png-bytes".getBytes(StandardCharsets.UTF_8)
        );
    }
}
