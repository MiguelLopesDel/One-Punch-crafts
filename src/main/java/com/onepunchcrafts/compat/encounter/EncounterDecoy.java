package com.onepunchcrafts.compat.encounter;

import com.mojang.authlib.GameProfile;
import net.minecraft.network.Connection;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * A stand-in "player" that rides along with an NPC while it fights a boss that only ever targets players
 * (Draconic Evolution's Chaos Guardian picks its targets from the world's player list). The boss sees a
 * player where the NPC is and fights it; every blow that lands on the decoy is passed on to the NPC.
 *
 * It exists only during that encounter and is never sent to clients, never saved, and drops every packet.
 * It changes who the boss attacks, not how damage on the boss is judged: the NPC's own blows still go by
 * the boss's rules.
 */
public final class EncounterDecoy extends ServerPlayer {
    private final Mob owner;

    private EncounterDecoy(MinecraftServer server, ServerLevel level, Mob owner) {
        // A stable identity per NPC, so repeated encounters do not pile up advancement and stat entries.
        super(server, level, new GameProfile(UUID.nameUUIDFromBytes(("onepunchcrafts:decoy/" + owner.getUUID())
                .getBytes(StandardCharsets.UTF_8)), owner.getName().getString()));
        this.owner = owner;
        new Silent(server, this);
        // Not invisible: bosses pick targets with combat targeting, which all but blinds them to invisible
        // players. It is never sent to clients anyway.
        setSilent(true);
        setNoGravity(true);
        noPhysics = true;
    }

    /** Puts a decoy for `owner` into its level. */
    public static EncounterDecoy spawn(Mob owner) {
        var level = (ServerLevel) owner.level();
        var decoy = new EncounterDecoy(level.getServer(), level, owner);
        decoy.follow();
        level.addFreshEntity(decoy);
        return decoy;
    }

    /** Stays exactly where the NPC is, so the boss's attacks land on it. */
    public void follow() {
        absMoveTo(owner.getX(), owner.getY(), owner.getZ(), owner.getYRot(), owner.getXRot());
        setDeltaMovement(owner.getDeltaMovement());
        if (isAddedToWorld()) serverLevel().getChunkSource().move(this);
    }

    public boolean usable() {
        return !isRemoved() && owner.isAlive() && !owner.isRemoved() && owner.level() == level();
    }

    /** Only the provoked boss's blows reach the NPC; anything else already hits the NPC itself, where it stands. */
    @Override public boolean hurt(DamageSource source, float amount) {
        if (!usable() || source.getEntity() == null || source.getEntity() != owner.getTarget()) return false;
        owner.hurt(source, amount);
        return true;
    }

    /** Players aim at the NPC, never at its decoy. */
    @Override public boolean isPickable() {
        return false;
    }

    @Override public void die(DamageSource source) {
        discard();
    }

    @Override public void tick() {
        if (!usable()) discard();
    }

    /** Never shown to anyone. */
    @Override public boolean broadcastToPlayer(ServerPlayer player) {
        return false;
    }

    /** A connection to nowhere that throws away everything it is sent, instead of queueing it forever. */
    private static final class Silent extends ServerGamePacketListenerImpl {
        Silent(MinecraftServer server, ServerPlayer player) {
            super(server, new Connection(PacketFlow.SERVERBOUND), player);
        }

        @Override public void send(Packet<?> packet) {}

        @Override public void send(Packet<?> packet, @Nullable PacketSendListener listener) {}
    }
}
