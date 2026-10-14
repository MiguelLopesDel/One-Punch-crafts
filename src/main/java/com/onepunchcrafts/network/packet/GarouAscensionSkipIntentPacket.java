package com.onepunchcrafts.network.packet;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.minecraft.MinecraftExecutionSink;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * The caster asks to skip their own ascension. Removing the effect runs its normal expiry,
 * so the form is handed over exactly as if the cinematic had finished.
 */
public record GarouAscensionSkipIntentPacket() {
    public GarouAscensionSkipIntentPacket(FriendlyByteBuf buffer) { this(); }
    public void encode(FriendlyByteBuf buffer) {}

    public void handle(Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        ServerPlayer player = context.getSender();
        if (player != null) {
            var state = HelpUtility.getSkillData(player).getPowerState();
            if (state.tags().contains(GarouContent.TAG_ASCENDING))
                state.effects().remove(GarouContent.EFFECT_COSMIC_ASCENSION, new MinecraftExecutionSink(player)::effect);
        }
        context.setPacketHandled(true);
    }
}
