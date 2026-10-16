package com.onepunchcrafts.common.diagnostics;

import com.onepunchcrafts.OnePunchCrafts;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.io.IOException;
import java.lang.management.LockInfo;
import java.lang.management.ManagementFactory;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadInfo;
import java.lang.management.ThreadMXBean;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;

/**
 * Catches a frozen server in the act. When the server thread stops ticking for a while (and the game is
 * not simply paused), a background thread writes every thread's full stack, held locks and any deadlock
 * to {@code hang-dumps/} in the game directory, and logs the server thread's stack. It writes again
 * later in the same stall, so two dumps show whether the server is stuck in one place (a deadlock or a
 * blocking wait) or spinning through a loop. Only reads; it never stops or interrupts anything.
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ServerHangWatchdog {
    /** Seconds without a tick after which a dump is written, again and again within one stall. */
    static final long[] DUMP_AFTER_SECONDS = {10, 30, 90};
    /** Shutting down a large modpack (Forge restoring its registries) normally takes well over 10 s. */
    static final long STOPPING_GRACE_SECONDS = 60;

    private static volatile MinecraftServer server;
    private static volatile long lastTick;
    private static volatile boolean stopping;
    private static Thread watcher;

    private ServerHangWatchdog() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        server = event.getServer();
        lastTick = System.nanoTime();
        stopping = false;
        Field paused = pausedField(event.getServer());
        watcher = new Thread(() -> watch(event.getServer(), paused), "OnePunchCrafts hang watchdog");
        watcher.setDaemon(true);
        watcher.start();
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) lastTick = System.nanoTime();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        // keep watching: a shutdown that never finishes is a hang too
        stopping = true;
        lastTick = System.nanoTime();
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        server = null;
        if (watcher != null) watcher.interrupt();
        watcher = null;
    }

    private static void watch(MinecraftServer watched, Field paused) {
        int dumps = 0;
        long stallStart = lastTick;
        while (server == watched && !Thread.currentThread().isInterrupted()) {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                return;
            }
            long now = System.nanoTime();
            if (isPaused(watched, paused)) lastTick = now;
            long tick = lastTick;
            if (tick != stallStart) {
                stallStart = tick;
                dumps = 0;
            }
            long stalled = (now - tick) / 1_000_000_000L;
            if (stopping && stalled < STOPPING_GRACE_SECONDS) continue;
            if (dumps < DUMP_AFTER_SECONDS.length && stalled >= DUMP_AFTER_SECONDS[dumps]) {
                dumps++;
                dump(watched, stalled, dumps);
            }
        }
    }

    /** The integrated server stops ticking while its game is paused; that is not a hang. */
    private static Field pausedField(MinecraftServer server) {
        if (server.isDedicatedServer()) return null;
        try {
            return ObfuscationReflectionHelper.findField(server.getClass(), "f_120016_");
        } catch (RuntimeException e) {
            OnePunchCrafts.LOGGER.warn("[onepunchcrafts] hang watchdog cannot tell a paused game: {}", e.toString());
            return null;
        }
    }

    private static boolean isPaused(MinecraftServer server, Field paused) {
        try {
            return paused != null && paused.getBoolean(server);
        } catch (IllegalAccessException e) {
            return false;
        }
    }

    private static void dump(MinecraftServer watched, long stalled, int index) {
        Thread serverThread = watched.getRunningThread();
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();
        ThreadInfo[] infos = threads.dumpAllThreads(threads.isObjectMonitorUsageSupported(), threads.isSynchronizerUsageSupported());
        long[] deadlocked = threads.findDeadlockedThreads();
        String text = report(infos, serverThread == null ? -1 : serverThread.getId(), deadlocked,
                "server thread has not ticked for " + stalled + " s" + (stopping ? " (while stopping)" : "") + ", dump " + index);
        try {
            Path folder = watched.getServerDirectory().toPath().resolve("hang-dumps");
            Files.createDirectories(folder);
            Path file = folder.resolve("hang-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")) + "-" + index + ".txt");
            Files.writeString(file, text, StandardCharsets.UTF_8);
            OnePunchCrafts.LOGGER.error("[onepunchcrafts] server frozen for {} s; all thread stacks written to {}", stalled, file.toAbsolutePath());
        } catch (IOException e) {
            OnePunchCrafts.LOGGER.error("[onepunchcrafts] server frozen for {} s; could not write the dump: {}", stalled, e.toString());
        }
        if (serverThread != null) {
            StringBuilder stack = new StringBuilder();
            for (StackTraceElement frame : serverThread.getStackTrace()) stack.append("\n\tat ").append(frame);
            OnePunchCrafts.LOGGER.error("[onepunchcrafts] server thread stack:{}", stack);
        }
    }

    /** Every thread's full stack (the server thread first), with the locks it holds and waits on. */
    static String report(ThreadInfo[] infos, long serverThreadId, long[] deadlocked, String headline) {
        StringBuilder out = new StringBuilder("OnePunchCrafts hang dump: ").append(headline).append('\n')
                .append("time: ").append(LocalDateTime.now()).append('\n');
        if (deadlocked != null && deadlocked.length > 0)
            out.append("DEADLOCK between thread ids ").append(Arrays.toString(deadlocked)).append('\n');
        out.append('\n');
        ThreadInfo[] sorted = infos.clone();
        Arrays.sort(sorted, Comparator.comparing((ThreadInfo info) -> info == null || info.getThreadId() != serverThreadId)
                .thenComparing(info -> info == null ? "" : info.getThreadName()));
        for (ThreadInfo info : sorted) {
            if (info == null) continue;
            out.append('"').append(info.getThreadName()).append("\" id=").append(info.getThreadId())
                    .append(' ').append(info.getThreadState());
            if (info.getLockName() != null) out.append(" waiting on ").append(info.getLockName());
            if (info.getLockOwnerName() != null)
                out.append(" owned by \"").append(info.getLockOwnerName()).append("\" id=").append(info.getLockOwnerId());
            out.append('\n');
            // ThreadInfo.toString() cuts stacks at 8 frames; the culprit is often deeper
            StackTraceElement[] stack = info.getStackTrace();
            MonitorInfo[] monitors = info.getLockedMonitors();
            for (int depth = 0; depth < stack.length; depth++) {
                out.append("\tat ").append(stack[depth]).append('\n');
                for (MonitorInfo monitor : monitors)
                    if (monitor.getLockedStackDepth() == depth) out.append("\t- locked ").append(monitor).append('\n');
            }
            for (LockInfo lock : info.getLockedSynchronizers()) out.append("\t- holds ").append(lock).append('\n');
            out.append('\n');
        }
        return out.toString();
    }
}
