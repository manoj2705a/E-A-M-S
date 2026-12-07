package eams.backend.attendance.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Spring configuration providing attendance time-source beans anchored to IST ({@code Asia/Kolkata}).
 */
@Configuration
public class AttendanceConfig {

    private static final ZoneId ATTENDANCE_ZONE = ZoneId.of("Asia/Kolkata");

    /**
     * Provides the server-side {@link Clock} configured with the {@code Asia/Kolkata} timezone
     * for attendance business dates and punch timing evaluations.
     */
    @Bean
    public Clock attendanceClock() {
        return Clock.system(ATTENDANCE_ZONE);
    }
}
