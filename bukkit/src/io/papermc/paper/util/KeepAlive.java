// SPDX-License-Identifier: GPL-3.0-only
package io.papermc.paper.util;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayDeque;

/**
 * Paper's keep-alive state of a connection, carried by {@code CommonListenerCookie} from one
 * packet listener to the next: when the last keep-alive went out and the average latency over the
 * last minute and the last five seconds. Plugins create one for the connection of a fake player
 * (NpcPlugin's NPC latency option builds its cookie with a new one). Soulshale's core measures the
 * real players' latency; this object only holds what is put into it.
 */
public class KeepAlive {
    /** When the last keep-alive went out ({@link System#nanoTime()}). */
    public long lastKeepAliveTx = System.nanoTime();

    /** Average latency over the last minute. */
    public final PingCalculator pingCalculator1m = new PingCalculator(60_000_000_000L);

    /** Average latency over the last five seconds. */
    public final PingCalculator pingCalculator5s = new PingCalculator(5_000_000_000L);

    public KeepAlive() {}

    /** A copy for the next listener of the same connection (configuration to game and back). */
    public KeepAlive copyForListenerHandoff() {
        KeepAlive copy = new KeepAlive();
        copy.lastKeepAliveTx = lastKeepAliveTx;
        copy.pingCalculator1m.copyFrom(pingCalculator1m);
        copy.pingCalculator5s.copyFrom(pingCalculator5s);
        return copy;
    }

    /** A keep-alive sent and not answered yet. */
    public record PendingKeepAlive(long txTimeNS, long challengeId) {}

    /** An answered keep-alive: when it went out and when its answer came. */
    public record KeepAliveResponse(long txTimeNS, long rxTimeNS) {
        public long latencyNS() {
            return rxTimeNS - txTimeNS;
        }
    }

    /** The average latency of the responses whose keep-alive went out within the last {@code intervalNS}. */
    public static final class PingCalculator {
        private final long intervalNS;
        private final ArrayDeque<KeepAliveResponse> responses = new ArrayDeque<>();
        private long timeSumNS;
        private int timeSumCount;
        private volatile long lastAverageNS;

        public PingCalculator(long intervalNS) {
            this.intervalNS = intervalNS;
        }

        private synchronized void copyFrom(PingCalculator other) {
            synchronized (other) {
                responses.clear();
                responses.addAll(other.responses);
                timeSumNS = other.timeSumNS;
                timeSumCount = other.timeSumCount;
                lastAverageNS = other.lastAverageNS;
            }
        }

        /** Adds a response and drops those that went out more than the interval before it. */
        public synchronized void update(KeepAliveResponse response) {
            responses.addLast(response);
            timeSumNS += response.latencyNS();
            timeSumCount++;
            long oldest = response.txTimeNS() - intervalNS;
            while (!responses.isEmpty() && responses.peekFirst().txTimeNS() < oldest) {
                KeepAliveResponse old = responses.removeFirst();
                timeSumNS -= old.latencyNS();
                timeSumCount--;
            }
            lastAverageNS = timeSumCount == 0 ? 0 : timeSumNS / timeSumCount;
        }

        public int getAvgLatencyMS() {
            return (int) (getAvgLatencyNS() / 1_000_000L);
        }

        public long getAvgLatencyNS() {
            return lastAverageNS;
        }

        /** The latencies of the responses in the interval, oldest first. */
        public synchronized LongArrayList getAllNS() {
            LongArrayList all = new LongArrayList(responses.size());
            for (KeepAliveResponse r : responses) {
                all.add(r.latencyNS());
            }
            return all;
        }
    }
}
