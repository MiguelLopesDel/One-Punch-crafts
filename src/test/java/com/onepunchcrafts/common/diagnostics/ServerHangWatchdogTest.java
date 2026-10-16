package com.onepunchcrafts.common.diagnostics;

import org.junit.jupiter.api.Test;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerHangWatchdogTest {
    private static void deep(int depth, CountDownLatch inside, CountDownLatch release) throws InterruptedException {
        if (depth > 0) {
            deep(depth - 1, inside, release);
            return;
        }
        synchronized (ServerHangWatchdogTest.class) {
            inside.countDown();
            release.await();
        }
    }

    @Test
    void theReportPutsTheServerThreadFirstWithItsWholeStackAndLocks() throws Exception {
        CountDownLatch inside = new CountDownLatch(1), release = new CountDownLatch(1);
        Thread stuck = new Thread(() -> {
            try {
                deep(20, inside, release);
            } catch (InterruptedException ignored) {
            }
        }, "Server thread");
        stuck.start();
        inside.await();
        try {
            var threads = ManagementFactory.getThreadMXBean();
            ThreadInfo[] infos = threads.dumpAllThreads(true, true);
            String report = ServerHangWatchdog.report(infos, stuck.getId(), null, "test");
            String first = report.substring(report.indexOf('"'));
            assertTrue(first.startsWith("\"Server thread\""), "server thread first:\n" + first.substring(0, 200));
            // deeper than ThreadInfo.toString's 8 frames
            long frames = first.substring(0, first.indexOf("\n\n")).lines().filter(l -> l.contains(".deep(")).count();
            assertTrue(frames > 8, "full stack, got " + frames + " frames of deep()");
            assertTrue(first.substring(0, first.indexOf("\n\n")).contains("- locked"), "the held monitor is shown");
        } finally {
            release.countDown();
            stuck.join();
        }
    }
}
