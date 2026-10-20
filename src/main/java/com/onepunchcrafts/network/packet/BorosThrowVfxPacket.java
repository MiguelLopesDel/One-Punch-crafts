package com.onepunchcrafts.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import java.util.List;
import java.util.function.Supplier;

/** Authoritative finite launch state, independent of a rider or the caster's next action. */
public record BorosThrowVfxPacket(int victim,Vec3 point,Vec3 launch,int age,boolean done,List<BlockPos> debris) {
    public BorosThrowVfxPacket(FriendlyByteBuf b){this(b.readVarInt(),read(b),read(b),b.readVarInt(),b.readBoolean(),b.readList(FriendlyByteBuf::readBlockPos));}
    private static Vec3 read(FriendlyByteBuf b){return new Vec3(b.readDouble(),b.readDouble(),b.readDouble());}
    public void encode(FriendlyByteBuf b){b.writeVarInt(victim);for(Vec3 v:List.of(point,launch)){b.writeDouble(v.x);b.writeDouble(v.y);b.writeDouble(v.z);}
        b.writeVarInt(age);b.writeBoolean(done);b.writeCollection(debris,FriendlyByteBuf::writeBlockPos);}
    public static void handle(BorosThrowVfxPacket p,Supplier<NetworkEvent.Context> context){
        context.get().enqueueWork(()->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->
                com.onepunchcrafts.client.render.BorosThrowRenderer.accept(p)));context.get().setPacketHandled(true);
    }
}
