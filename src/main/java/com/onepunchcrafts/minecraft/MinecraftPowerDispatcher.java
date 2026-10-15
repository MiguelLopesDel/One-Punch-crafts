package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.util.HelpUtility;
import com.onepunchcrafts.runtime.OnePunchRuntime;
import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.ability.AbilityContext;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.PowerStateSnapshotPacket;
import com.onepunchcrafts.runtime.state.PowerState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Forge/Minecraft inbound Adapter for primary attack, cast and tick intents. */
public final class MinecraftPowerDispatcher {
    private MinecraftPowerDispatcher() {}

    public static boolean primaryAttack(ServerPlayer player, Entity target) {
        if (!(target instanceof LivingEntity living)) return false;
        PowerState state = HelpUtility.getSkillData(player).getPowerState();
        boolean handled = OnePunchRuntime.POWERS.primaryAttack(state, context(player, state, Optional.of(living), List.of()),
                new MinecraftExecutionSink(player));
        if (handled && GarouContent.FLOWING_WATER.equals(state.abilities().selectedTechnique()))
            GarouAnimation.play(player, state.tags().contains(GarouContent.TAG_MODE_SAITAMA)
                    ? "garou_mode_saitama_punch" : "garou_jab", 7);
        return handled;
    }

    public static void activate(ServerPlayer player, Id techniqueId) {
        PowerState state = HelpUtility.getSkillData(player).getPowerState();
        Optional<LivingEntity> primary = Optional.empty();
        List<String> captured = List.of();
        if (techniqueId.equals(SaitamaContent.QUICK_BACKSTAB)) primary = rayTarget(player, 300);
        if (techniqueId.equals(SaitamaContent.NORMAL_PUNCHES_IN_AREA)) {
            AABB area = player.getBoundingBox().inflate(50, 53, 50);
            captured = player.serverLevel().getEntitiesOfClass(LivingEntity.class, area,
                    entity -> entity != player && entity.isAlive()).stream()
                    .sorted(Comparator.comparingDouble(player::distanceToSqr)).map(Entity::getStringUUID).toList();
        }
        if (garouNeedsTarget(techniqueId)) primary = rayTarget(player,
                techniqueId.equals(GarouContent.NUCLEAR_FISSION) ? MinecraftExecutionSink.NUCLEAR_REACH : 48);
        OnePunchRuntime.POWERS.activate(state, techniqueId, context(player, state, primary, captured),
                new MinecraftExecutionSink(player));
        // Cast techniques can add/remove form and mode tags immediately. The
        // owning client needs that authoritative view for the HUD and local
        // cosmic material; the VFX packet remains the remote presentation.
        NetworkRegister.sendToPlayer(player, new PowerStateSnapshotPacket(PowerStateCodec.encode(state)));
    }

    public static void tick(ServerPlayer player) {
        PowerState state = HelpUtility.getSkillData(player).getPowerState();
        if (!state.powerSetId().equals(PowerState.NONE))
            OnePunchRuntime.POWERS.tick(state, player.serverLevel().getGameTime(), new MinecraftExecutionSink(player));
        SaitamaMinecraftSystem.tick(player);
        GarouMinecraftSystem.tick(player);
    }

    private static AbilityContext context(ServerPlayer player, PowerState state, Optional<LivingEntity> target,
                                          List<String> captured) {
        Vec3 look = player.getLookAngle();
        return new AbilityContext(player.getStringUUID(), player.serverLevel().getGameTime(),
                target.map(Entity::getStringUUID), captured, state.powerSetId(), Map.of(
                "origin_x", player.getX(), "origin_y", player.getY(), "origin_z", player.getZ(),
                "look_x", look.x, "look_y", look.y, "look_z", look.z));
    }

    private static Optional<LivingEntity> rayTarget(ServerPlayer player, double range) {
        Vec3 start = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        AABB bounds = new AABB(start, start.add(look.scale(range))).inflate(1);
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class, bounds, entity -> entity != player && entity.isAlive())
                .stream().filter(entity -> {
                    Vec3 to = entity.getBoundingBox().getCenter().subtract(start);
                    return to.normalize().dot(look) > 0.995;
                }).min(Comparator.comparingDouble(player::distanceToSqr));
    }

    private static boolean garouNeedsTarget(Id technique) {
        return technique.equals(GarouContent.GOD_SLAYER) || technique.equals(GarouContent.OPPONENT_MODE)
                || technique.equals(GarouContent.GRAVITY_KNUCKLE) || technique.equals(GarouContent.NUCLEAR_FISSION)
                || technique.equals(GarouContent.NUCLEAR_GRAVITY_KNUCKLE) || technique.equals(GarouContent.PORTAL_STRIKE)
                || technique.equals(GarouContent.PORTAL_COMBO) || technique.equals(GarouContent.COSMIC_CALAMITY);
    }
}
