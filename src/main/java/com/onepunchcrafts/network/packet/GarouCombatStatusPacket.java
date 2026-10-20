package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.client.power.GarouCombatClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/** Small owning-player HUD snapshot; it is not a full PowerState snapshot. */
public record GarouCombatStatusPacket(int targetId, boolean guarding, int parryTicks, boolean flying, boolean traversing, boolean restrained, boolean baseNoGravity, int combatLiftTicks) {
    public GarouCombatStatusPacket(int targetId, boolean guarding, int parryTicks, boolean flying, boolean traversing,
                                   boolean restrained, boolean baseNoGravity) {
        this(targetId, guarding, parryTicks, flying, traversing, restrained, baseNoGravity, 0);
    }
    public GarouCombatStatusPacket(int targetId, boolean guarding, int parryTicks, boolean flying, boolean traversing) {
        this(targetId,guarding,parryTicks,flying,traversing,false,false);
    }
    public GarouCombatStatusPacket(FriendlyByteBuf buffer) {
        this(buffer.readInt(), buffer.readBoolean(), buffer.readVarInt(), buffer.readBoolean(), buffer.readBoolean(),buffer.readBoolean(),buffer.readBoolean(),buffer.readVarInt());
    }
    public void encode(FriendlyByteBuf buffer) {
        buffer.writeInt(targetId); buffer.writeBoolean(guarding); buffer.writeVarInt(parryTicks); buffer.writeBoolean(flying); buffer.writeBoolean(traversing);buffer.writeBoolean(restrained);buffer.writeBoolean(baseNoGravity);buffer.writeVarInt(combatLiftTicks);
    }
    public void handle(Supplier<NetworkEvent.Context> supplier) {
        var context = supplier.get();
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> GarouCombatClient.status(this)));
        context.setPacketHandled(true);
    }
}
