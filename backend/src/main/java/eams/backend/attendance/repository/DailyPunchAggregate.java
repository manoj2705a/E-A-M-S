package eams.backend.attendance.repository;

import eams.backend.attendance.entity.PunchTimingStatus;
import eams.backend.attendance.entity.PunchType;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Projection record holding grouped punch counts by {@link PunchType} and {@link PunchTimingStatus},
 * with shared aggregation helpers for HR dashboards and attendance reports.
 */
public record DailyPunchAggregate(
        PunchType punchType,
        PunchTimingStatus timingStatus,
        long punchCount
) {

    /**
     * Aggregates a list of {@link DailyPunchAggregate} rows into total punch count and
     * zero-filled immutable maps for every {@link PunchType} and {@link PunchTimingStatus}.
     */
    public static AggregatedPunchCounts summarize(List<DailyPunchAggregate> aggregates) {
        EnumMap<PunchType, Long> byType = new EnumMap<>(PunchType.class);
        for (PunchType type : PunchType.values()) {
            byType.put(type, 0L);
        }

        EnumMap<PunchTimingStatus, Long> byStatus = new EnumMap<>(PunchTimingStatus.class);
        for (PunchTimingStatus status : PunchTimingStatus.values()) {
            byStatus.put(status, 0L);
        }

        long total = 0L;
        if (aggregates != null) {
            for (DailyPunchAggregate row : aggregates) {
                if (row == null || row.punchCount() <= 0L) {
                    continue;
                }
                total += row.punchCount();
                if (row.punchType() != null) {
                    byType.merge(row.punchType(), row.punchCount(), Long::sum);
                }
                if (row.timingStatus() != null) {
                    byStatus.merge(row.timingStatus(), row.punchCount(), Long::sum);
                }
            }
        }

        return new AggregatedPunchCounts(
                total,
                Collections.unmodifiableMap(byType),
                Collections.unmodifiableMap(byStatus)
        );
    }

    /**
     * Immutable aggregated punch counts across {@link PunchType} and {@link PunchTimingStatus}.
     */
    public record AggregatedPunchCounts(
            long totalPunches,
            Map<PunchType, Long> punchesByType,
            Map<PunchTimingStatus, Long> punchesByTimingStatus
    ) {
    }
}
