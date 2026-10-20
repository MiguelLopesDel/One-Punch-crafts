package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.minecraft.GarouCombatSystem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Input intents only. Position, velocity, target and successful defense are decided by the server. */
public record GarouCombatInputPacket(int sequence, int flags) {
    public static final int FORWARD = 1, BACK = 2, LEFT = 4, RIGHT = 8, JUMP = 16, DESCEND = 32,
            GUARD = 64, DASH = 128, TARGET = 256, PURSUE = 512, SUSPEND = 1024, BOOST = 2048, AIR_JUMP = 4096, HEAVY_ATTACK = 8192, DASH_HELD = 16384;
    public static final int ALL = 32767;

    public GarouCombatInputPacket(FriendlyByteBuf buffer) { this(buffer.readVarInt(), buffer.readVarInt()); }
    public void encode(FriendlyByteBuf buffer) { buffer.writeVarInt(sequence); buffer.writeVarInt(flags); }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        var player = context.getSender();
        if (player != null && (flags & ~ALL) == 0 && sequence >= 0)
            GarouCombatSystem.input(player, sequence, flags);
        context.setPacketHandled(true);
    }
}
