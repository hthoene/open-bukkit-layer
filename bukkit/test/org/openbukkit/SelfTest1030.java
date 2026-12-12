// SPDX-License-Identifier: GPL-3.0-only
package org.openbukkit;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.locks.ReentrantLock;

/**
 * #1030: the Java thread dump of the hang report. Without a deadlock it lists every thread with
 * its stack; two threads that wait for each other's lock come first, with the lock each waits
 * for and its holder. Registering without a server that offers hang reports does nothing.
 */
final class SelfTest1030 {
    private SelfTest1030() {}

    private static void check(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError(what);
        }
    }

    static void run() throws InterruptedException {
        HangReport.register();
        String calm = HangReport.dump();
        check(
                calm.startsWith("No deadlocked Java threads.\n"),
                "dump without deadlock: " + calm.lines().findFirst());
        check(calm.contains("\"" + Thread.currentThread().getName() + "\" #"), "dump names this thread");
        check(calm.contains("org.openbukkit.HangReport.dump("), "dump has this thread's stack");

        ReentrantLock first = new ReentrantLock();
        ReentrantLock second = new ReentrantLock();
        CountDownLatch holding = new CountDownLatch(2);
        Thread a = new Thread(() -> crossed(first, second, holding), "selftest-deadlock-a");
        Thread b = new Thread(() -> crossed(second, first, holding), "selftest-deadlock-b");
        a.setDaemon(true);
        b.setDaemon(true);
        a.start();
        b.start();
        try {
            holding.await();
            String dump = "";
            for (int i = 0; i < 200 && !dump.startsWith("Deadlocked"); i++) {
                Thread.sleep(10);
                dump = HangReport.dump();
            }
            check(
                    dump.startsWith("Deadlocked Java threads:\n"),
                    "deadlock found: " + dump.lines().findFirst());
            String head = dump.substring(0, dump.indexOf("Java threads ("));
            check(
                    head.contains("\"selftest-deadlock-a\"") && head.contains("held by \"selftest-deadlock-b\""),
                    "deadlocked thread a with its lock holder: " + head);
            check(
                    head.contains("\"selftest-deadlock-b\"") && head.contains("held by \"selftest-deadlock-a\""),
                    "deadlocked thread b with its lock holder: " + head);
            check(head.contains("    holds java.util.concurrent.locks.ReentrantLock"), "held locks listed: " + head);
        } finally {
            a.interrupt();
            b.interrupt();
            a.join(5000);
            b.join(5000);
        }
        check(!a.isAlive() && !b.isAlive(), "deadlocked test threads end");
    }

    /** Takes {@code mine}, then waits for {@code theirs}: with a partner the other way round, a deadlock. */
    private static void crossed(ReentrantLock mine, ReentrantLock theirs, CountDownLatch holding) {
        mine.lock();
        try {
            holding.countDown();
            holding.await();
            theirs.lockInterruptibly();
            theirs.unlock();
        } catch (InterruptedException e) {
            // ended by the test
        } finally {
            mine.unlock();
        }
    }
}
