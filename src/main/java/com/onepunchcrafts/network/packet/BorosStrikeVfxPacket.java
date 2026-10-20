package com.onepunchcrafts.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** Confirmed world contact, with visual size independent of damage radius. */
public record BorosStrikeVfxPacket(Vec3 point,Vec3 direction,int style,int target) {
    public BorosStrikeVfxPacket(FriendlyByteBuf b){this(new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),
            new Vec3(b.readFloat(),b.readFloat(),b.readFloat()),b.readUnsignedByte(),b.readInt());}
    public void encode(FriendlyByteBuf b){b.writeDouble(point.x);b.writeDouble(point.y);b.writeDouble(point.z);
        b.writeFloat((float)direction.x);b.writeFloat((float)direction.y);b.writeFloat((float)direction.z);b.writeByte(style);b.writeInt(target);}
    public static void handle(BorosStrikeVfxPacket p,Supplier<NetworkEvent.Context> context){
        context.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->
                com.onepunchcrafts.client.render.BorosStrikeRenderer.add(p)));
        context.get().setPacketHandled(true);
    }
}
