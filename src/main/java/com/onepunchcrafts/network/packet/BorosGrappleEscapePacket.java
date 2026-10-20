package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.common.entity.BorosEntity;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import java.util.function.Supplier;

/** Escape intent only; the server validates both the power and the actual hostile hold. */
public final class BorosGrappleEscapePacket {
    public BorosGrappleEscapePacket() {}
    public BorosGrappleEscapePacket(FriendlyByteBuf buffer) {}
    public void encode(FriendlyByteBuf buffer) {}
    public void handle(Supplier<NetworkEvent.Context> context) {
        var player=context.get().getSender();
        if(player!=null && player.getVehicle() instanceof BorosEntity boros)boros.saitamaEscape(player);
        context.get().setPacketHandled(true);
    }
}
