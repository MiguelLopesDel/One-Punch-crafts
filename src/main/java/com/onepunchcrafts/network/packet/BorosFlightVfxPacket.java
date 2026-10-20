package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.client.render.BorosFlightVfxRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.List;
import java.util.function.Supplier;

/** Server-authored flight motion and a bounded list of heated surface blocks. */
public record BorosFlightVfxPacket(int actor, Vec3 position, Vec3 velocity, float speed, int form, boolean active, Vec3 passageOrigin, List<BlockPos> hot,List<BlockPos> debris) {
    public BorosFlightVfxPacket(FriendlyByteBuf buf) {
        this(buf.readVarInt(),readVec(buf),readVec(buf),buf.readFloat(),buf.readVarInt(),buf.readBoolean(),readVec(buf),buf.readList(FriendlyByteBuf::readBlockPos),buf.readList(FriendlyByteBuf::readBlockPos));
    }
    private static Vec3 readVec(FriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble());
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(actor);
        for (Vec3 v : List.of(position,velocity)) {buf.writeDouble(v.x);buf.writeDouble(v.y);buf.writeDouble(v.z);}
        buf.writeFloat(speed);buf.writeVarInt(form);buf.writeBoolean(active);
        buf.writeDouble(passageOrigin.x);buf.writeDouble(passageOrigin.y);buf.writeDouble(passageOrigin.z);
        buf.writeCollection(hot,FriendlyByteBuf::writeBlockPos);
        buf.writeCollection(debris,FriendlyByteBuf::writeBlockPos);
    }
    public static void handle(BorosFlightVfxPacket msg,Supplier<NetworkEvent.Context> context) {
        context.get().enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,() -> () ->
                BorosFlightVfxRenderer.accept(msg)));
        context.get().setPacketHandled(true);
    }
}
