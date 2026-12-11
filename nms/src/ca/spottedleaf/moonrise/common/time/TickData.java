// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.common.time;

/**
 * The tick time statistics of one interval that Paper keeps on its server
 * ({@code MinecraftServer.tickTimes5s}, ...), which tick monitors such as TabTPS read. The values
 * are Soulshale's measured durations of its last ticks (at most 100); without them every tick of
 * the interval shows the average tick time.
 */
public final class TickData {
    /** The most ticks a report lists: the server keeps the durations of its last 100. */
    private static final long MAX_TICKS = 100;

    private final long intervalNanos;

    public TickData(long intervalNanos) {
        this.intervalNanos = intervalNanos;
    }

    /** The interval's report; null when the server has not measured a tick yet. */
    public TickReportData generateTickReport(TickTime inProgress, long now, long nanosecondsPerTick) {
        int ticks = (int) Math.clamp(intervalNanos / Math.max(nanosecondsPerTick, 1), 1, MAX_TICKS);
        long[] measured = org.openbukkit.nms.Nms.tickTimes();
        if (measured != null) {
            long[] times = java.util.Arrays.stream(measured)
                    .limit(ticks)
                    .filter(t -> t > 0)
                    .toArray();
            if (times.length > 0) {
                return new TickReportData(new SegmentedAverage(times));
            }
        }
        long average = Math.round(org.openbukkit.nms.Nms.averageTickMillis() * 1_000_000);
        if (average <= 0) {
            return null;
        }
        long[] times = new long[ticks];
        java.util.Arrays.fill(times, average);
        return new TickReportData(new SegmentedAverage(times));
    }

    /** A report: the time each tick of the interval took. */
    public record TickReportData(SegmentedAverage timePerTickData) {}

    /** Tick times in nanoseconds. */
    public record SegmentedAverage(long[] rawData) {}
}
