package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.minecraft.TableFlipSystem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Client to server: the key that started the Serious Table Flip was let go, so the slab is thrown now. */
public class TableFlipReleasePacket {
    public TableFlipReleasePacket() {}

    public TableFlipReleasePacket(FriendlyByteBuf buf) {}

    public void encode(FriendlyByteBuf buf) {}

    public static void handle(TableFlipReleasePacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            var player = ctx.get().getSender();
            if (player != null) TableFlipSystem.release(player);
        });
        ctx.get().setPacketHandled(true);
    }
}
