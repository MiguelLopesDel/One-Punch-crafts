package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.AnimationPacket;
import com.onepunchcrafts.util.TickScheduler;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Authoritative animation broadcast for Garou's runtime-owned Techniques. */
public final class GarouAnimation {
    private static final double RANGE = 192.0;
    private static final ConcurrentHashMap<String, AtomicLong> PLAYBACKS = new ConcurrentHashMap<>();

    private GarouAnimation() {}

    /** Cuts the current animation short (a broken technique). */
    public static void stop(ServerPlayer player) {
        PLAYBACKS.computeIfAbsent(player.getStringUUID(), ignored -> new AtomicLong()).incrementAndGet();
        NetworkRegister.sendToNearby(player.serverLevel(), player.position(), RANGE,
                new AnimationPacket(player.getStringUUID(), "stop"));
    }

    public static void play(ServerPlayer player, String animation, int durationTicks) {
        ServerLevel level = player.serverLevel();
        long playback = PLAYBACKS.computeIfAbsent(player.getStringUUID(), ignored -> new AtomicLong()).incrementAndGet();
        NetworkRegister.sendToNearby(level, player.position(), RANGE,
                new AnimationPacket(player.getStringUUID(), animation));
        TickScheduler.scheduleFromHere(Duration.ofMillis(Math.max(1, durationTicks) * 50L), () -> {
            AtomicLong latest = PLAYBACKS.get(player.getStringUUID());
            if (latest != null && latest.get() == playback)
                NetworkRegister.sendToNearby(level, player.position(), RANGE,
                        new AnimationPacket(player.getStringUUID(), "stop"));
        });
    }
}
