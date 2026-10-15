package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.client.render.NuclearBlastRenderer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** A nuclear blast went off: where, how big, and how long the flash blinds this particular player. */
public final class NuclearBlastPacket {
    public final int casterId;
    public final Vec3 centre;
    public final int scale;
    public final int blindTicks;

    public NuclearBlastPacket(int casterId, Vec3 centre, int scale, int blindTicks) {
        this.casterId = casterId;
        this.centre = centre;
        this.scale = scale;
        this.blindTicks = blindTicks;
    }

    public NuclearBlastPacket(FriendlyByteBuf buf) {
        casterId = buf.readVarInt();
        centre = new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        scale = buf.readVarInt();
        blindTicks = buf.readVarInt();
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(casterId);
        buf.writeDouble(centre.x);
        buf.writeDouble(centre.y);
        buf.writeDouble(centre.z);
        buf.writeVarInt(scale);
        buf.writeVarInt(blindTicks);
    }

    public static void handle(NuclearBlastPacket message, Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                NuclearBlastRenderer.add(message.centre, message.scale, message.blindTicks)));
        context.get().setPacketHandled(true);
    }
}
