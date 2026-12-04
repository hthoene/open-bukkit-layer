// SPDX-License-Identifier: Apache-2.0
package ca.spottedleaf.moonrise.common.time;

/**
 * The tick time statistics of one interval that Paper keeps on its server
 * ({@code MinecraftServer.tickTimes5s}, ...), which tick monitors such as TabTPS read. The values
 * come from Soulshale's measured tick time: every tick of the interval shows its average.
 */
public final class TickData {
    /** The most ticks a report lists; every entry has the same value. */
    private static final long MAX_TICKS = 100;

    private final long intervalNanos;

    public TickData(long intervalNanos) {
        this.intervalNanos = intervalNanos;
    }

    /** The interval's report; null when the server has not measured a tick yet. */
    public TickReportData generateTickReport(TickTime inProgress, long now, long nanosecondsPerTick) {
        long average = Math.round(dev.soulshale.nms.Nms.averageTickMillis() * 1_000_000);
        if (average <= 0) {
            return null;
        }
        long ticks = Math.clamp(intervalNanos / Math.max(nanosecondsPerTick, 1), 1, MAX_TICKS);
        long[] times = new long[(int) ticks];
        java.util.Arrays.fill(times, average);
        return new TickReportData(new SegmentedAverage(times));
    }

    /** A report: the time each tick of the interval took. */
    public record TickReportData(SegmentedAverage timePerTickData) {}

    /** Tick times in nanoseconds. */
    public record SegmentedAverage(long[] rawData) {}
}
