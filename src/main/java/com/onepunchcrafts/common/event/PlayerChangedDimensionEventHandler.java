package com.onepunchcrafts.common.event;

import com.onepunchcrafts.OnePunchCrafts;
import com.onepunchcrafts.common.capability.OnePunchPlayer;
import com.onepunchcrafts.minecraft.PowerStateCodec;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.PowerStateSnapshotPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static com.onepunchcrafts.OnePunchCrafts.WITHOUT_PACK;

@Mod.EventBusSubscriber
public class PlayerChangedDimensionEventHandler {

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            OnePunchPlayer onePunchPlayer = player.getCapability(OnePunchCrafts.ONE_PLAYER_CAPABILITY).orElse(new OnePunchPlayer(WITHOUT_PACK));
            // A cross-level teleportTo (commands, most modded portals) never resends the effects, so the
            // client's fresh player shows none while the server still holds them and never re-adds them.
            for (MobEffectInstance effect : player.getActiveEffects())
                player.connection.send(new ClientboundUpdateMobEffectPacket(player.getId(), effect));
            // The capability survives the trip server-side (Forge keeps caps on
            // normal dimension travel), but the client rebuilds a fresh, empty
            // one — so re-push both the legacy pack AND the v3 power state, the
            // same pair the login/respawn paths send. Without the snapshot the
            // client "stops being Saitama" even though the server still is.
            HelpUtility.syncWithPlayer(player, onePunchPlayer);
            NetworkRegister.sendToPlayer(player,
                    new PowerStateSnapshotPacket(PowerStateCodec.encode(onePunchPlayer.getPowerState())));
        }
    }
}
