package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.common.skills.boros.BorosPack;
import com.onepunchcrafts.minecraft.BorosFlightTrail;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** Read-only terrain resynchronization request. The client cannot authorize block removal. */
public record BorosFlightObstructionPacket(BlockPos position) {
    public BorosFlightObstructionPacket(FriendlyByteBuf buf){this(buf.readBlockPos());}
    public void encode(FriendlyByteBuf buf){buf.writeBlockPos(position);}
    public static void handle(BorosFlightObstructionPacket packet,Supplier<NetworkEvent.Context> context) {
        var ctx=context.get();var player=ctx.getSender();
        ctx.enqueueWork(()->{
            if(player!=null && BorosFlightTrail.active(player)
                    && HelpUtility.getSkillData(player).getSkillPack() instanceof BorosPack boros)
                boros.recoverFlightTerrain(player,packet.position);
        });
        ctx.setPacketHandled(true);
    }
}
