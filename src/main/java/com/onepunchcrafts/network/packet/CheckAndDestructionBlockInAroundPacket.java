package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.minecraft.SaitamaExtremeSpeedSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Legacy wire format. Coordinates no longer authorize terrain destruction. */
public class CheckAndDestructionBlockInAroundPacket {
    private final List<BlockPos> positions;
    public CheckAndDestructionBlockInAroundPacket(List<BlockPos> positions) {
        this.positions=List.copyOf(positions.subList(0,Math.min(256,positions.size())));
    }
    public CheckAndDestructionBlockInAroundPacket(FriendlyByteBuf buf) {
        int size=buf.readInt();
        if(size<0 || size>256)throw new IllegalArgumentException("Invalid legacy terrain request size");
        positions=new ArrayList<>(size);
        for(int i=0;i<size;i++)positions.add(buf.readBlockPos());
    }
    public void encode(FriendlyByteBuf buf) {
        buf.writeInt(positions.size());positions.forEach(buf::writeBlockPos);
    }
    public void handle(Supplier<NetworkEvent.Context> context) {
        var ctx=context.get();var player=ctx.getSender();
        ctx.enqueueWork(()->{if(player!=null)SaitamaExtremeSpeedSystem.prepareIntent(player);});
        ctx.setPacketHandled(true);
    }
}
