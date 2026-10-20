package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.client.render.MonsterGarouRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.UUID;
import java.util.function.Supplier;

/** Persistent physical stage plus one bounded extra-arm sequence, to trackers and owner. */
public record GarouMonsterizationPacket(int entityId, UUID uuid, int stage, int progress, long flurryAt, long guardedJabAt, boolean guarding) {
    public GarouMonsterizationPacket(int entityId, UUID uuid, int stage, int progress, long flurryAt) {
        this(entityId, uuid, stage, progress, flurryAt, Long.MIN_VALUE / 2, false);
    }
    public GarouMonsterizationPacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readUUID(), buf.readVarInt(), buf.readVarInt(), buf.readLong(), buf.readLong(), buf.readBoolean());
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(entityId); buf.writeUUID(uuid); buf.writeVarInt(stage);
        buf.writeVarInt(progress); buf.writeLong(flurryAt); buf.writeLong(guardedJabAt); buf.writeBoolean(guarding);
    }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> MonsterGarouRenderer.status(this)));
        context.setPacketHandled(true);
    }
}
