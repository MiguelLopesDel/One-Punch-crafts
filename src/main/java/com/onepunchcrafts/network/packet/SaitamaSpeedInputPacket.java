package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.minecraft.SaitamaExtremeSpeedSystem;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** Movement intent only; terrain positions are computed by the server. */
public record SaitamaSpeedInputPacket(int keys,float yaw) {
    public SaitamaSpeedInputPacket(FriendlyByteBuf buf){this(buf.readUnsignedByte(),buf.readFloat());}
    public void encode(FriendlyByteBuf buf){buf.writeByte(keys&63);buf.writeFloat(yaw);}
    public static void handle(SaitamaSpeedInputPacket packet,Supplier<NetworkEvent.Context> context) {
        var ctx=context.get();var player=ctx.getSender();
        ctx.enqueueWork(()->{if(player!=null)SaitamaExtremeSpeedSystem.input(player,packet.keys,packet.yaw);});
        ctx.setPacketHandled(true);
    }
}
