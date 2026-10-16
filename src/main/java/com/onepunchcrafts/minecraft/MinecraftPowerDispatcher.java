package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.util.HelpUtility;
import com.onepunchcrafts.runtime.OnePunchRuntime;
import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.ability.AbilityContext;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.GarouCombatInputPacket;
import com.onepunchcrafts.network.packet.PowerStateSnapshotPacket;
import com.onepunchcrafts.runtime.combat.MartialString;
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
import java.util.WeakHashMap;

/** Forge/Minecraft inbound Adapter for primary attack, cast and tick intents. */
public final class MinecraftPowerDispatcher {
    private MinecraftPowerDispatcher() {}

    /** Each player's place in Garou's basic jab, jab, cross string; a new player object starts afresh. */
    private static final Map<ServerPlayer, MartialString> MARTIAL_STRINGS = new WeakHashMap<>();
    /** Each Garou's fatigue from repeating a technique; a respawned player starts rested. */
    private static final Map<ServerPlayer, com.onepunchcrafts.runtime.combat.TechniqueFatigue> FATIGUE = new WeakHashMap<>();
    /** The techniques each Garou has just thrown, for finishers that crown a combo. */
    private static final Map<ServerPlayer, com.onepunchcrafts.runtime.combat.ComboChain> COMBOS = new WeakHashMap<>();

    /** Different techniques, other than `finisher`, this Garou has thrown in the last few seconds. */
    public static int comboVariety(ServerPlayer player, Id finisher) {
        var chain = COMBOS.get(player);
        return chain == null ? 0 : chain.variety(finisher, player.serverLevel().getGameTime());
    }

    private static void chain(ServerPlayer player, Id technique) {
        if (technique == null || !HelpUtility.getSkillData(player).getPowerState().powerSetId().equals(GarouContent.POWER_SET)) return;
        COMBOS.computeIfAbsent(player, ignored -> new com.onepunchcrafts.runtime.combat.ComboChain())
                .record(technique, player.serverLevel().getGameTime());
    }

    /**
     * Whether a fatigue-bound technique may be used now. Creative tries techniques out freely, as with
     * recharges. A refusal tells the player how long until it is back.
     */
    private static boolean rested(ServerPlayer player, Id technique) {
        var profile = GarouContent.fatigue(technique);
        if (profile.isEmpty() || player.isCreative()) return true;
        long now = player.serverLevel().getGameTime();
        var fatigue = FATIGUE.computeIfAbsent(player, ignored -> new com.onepunchcrafts.runtime.combat.TechniqueFatigue());
        if (fatigue.ready(technique, profile.get(), now)) return true;
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.fatigued",
                techniqueName(technique), String.format(java.util.Locale.ROOT, "%.1f",
                        fatigue.secondsLeft(technique, profile.get(), now))), true);
        return false;
    }

    /** Counts a use; the one that tires the technique says so. */
    private static void tire(ServerPlayer player, Id technique) {
        var profile = GarouContent.fatigue(technique);
        if (profile.isEmpty() || player.isCreative()) return;
        long now = player.serverLevel().getGameTime();
        var fatigue = FATIGUE.computeIfAbsent(player, ignored -> new com.onepunchcrafts.runtime.combat.TechniqueFatigue());
        if (fatigue.use(technique, profile.get(), now))
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.tired",
                    techniqueName(technique), String.format(java.util.Locale.ROOT, "%.0f", profile.get().recoverySeconds())), true);
    }

    private static net.minecraft.network.chat.Component techniqueName(Id technique) {
        return net.minecraft.network.chat.Component.translatable(
                OnePunchRuntime.REGISTRIES.techniques.require(technique).presentation().nameKey());
    }

    public static boolean primaryAttack(ServerPlayer player, Entity target) {
        if (!(target instanceof LivingEntity living)) return false;
        PowerState state = HelpUtility.getSkillData(player).getPowerState();
        boolean boxing = GarouContent.FLOWING_WATER.equals(state.abilities().selectedTechnique());
        int hit = boxing ? MARTIAL_STRINGS.computeIfAbsent(player, ignored -> new MartialString())
                .punch(player.serverLevel().getGameTime()) : 0;
        int held = GarouCombatSystem.heldFlags(player);
        MartialString.Finisher finisher = MartialString.Finisher.held(
                (held & GarouCombatInputPacket.BACK) != 0, (held & GarouCombatInputPacket.JUMP) != 0);
        AbilityContext context = context(player, state, Optional.of(living), List.of(), Map.of(
                GarouContent.PARAM_MARTIAL_HIT, (double) hit,
                GarouContent.PARAM_MARTIAL_FINISHER, (double) finisher.ordinal()));
        // a cosmic technique's punch (Nuclear Fission's) tires like its activation; the basic string does not
        Id selected = state.abilities().selectedTechnique();
        boolean tiring = selected != null && GarouContent.COSMIC_TECHNIQUES.contains(selected);
        if (tiring && !rested(player, selected)) return false;
        boolean handled = OnePunchRuntime.POWERS.primaryAttack(state, context, new MinecraftExecutionSink(player));
        if (handled && tiring) tire(player, selected);
        if (handled) chain(player, selected);
        if (handled) GarouCombatSystem.afterAttack(player);
        if (handled && boxing) {
            if (!MartialString.isFinisher(hit)) GarouAnimation.play(player, state.tags().contains(GarouContent.TAG_MODE_SAITAMA)
                    ? "garou_mode_saitama_punch" : "garou_jab", 7);
            else switch (finisher) {
                case CROSS -> GarouAnimation.play(player, "garou_cross", 9);
                case SIDE_KICK -> GarouAnimation.play(player, "garou_side_kick", 8);
                case UPPERCUT -> GarouAnimation.play(player, "garou_uppercut", 9);
            }
        }
        return handled;
    }

    public static void activate(ServerPlayer player, Id techniqueId) {
        PowerState state = HelpUtility.getSkillData(player).getPowerState();
        // held in a God Slayer storm, only a barrage of one's own can answer it
        if (GodSlayerHold.isHeld(player) && !techniqueId.equals(SaitamaContent.NORMAL_PUNCH)
                && !techniqueId.equals(GarouContent.GOD_SLAYER)) {
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.garou.god_slayer.held"), true);
            return;
        }
        Optional<LivingEntity> primary = Optional.empty();
        List<String> captured = List.of();
        if (techniqueId.equals(SaitamaContent.QUICK_BACKSTAB)) primary = rayTarget(player, 300);
        if (techniqueId.equals(SaitamaContent.NORMAL_PUNCHES_IN_AREA)) {
            AABB area = player.getBoundingBox().inflate(50, 53, 50);
            captured = player.serverLevel().getEntitiesOfClass(LivingEntity.class, area,
                    entity -> entity != player && entity.isAlive()).stream()
                    .sorted(Comparator.comparingDouble(player::distanceToSqr)).map(Entity::getStringUUID).toList();
        }
        if (garouNeedsTarget(techniqueId)) {
            double reach = techniqueId.equals(GarouContent.NUCLEAR_FISSION) ? MinecraftExecutionSink.NUCLEAR_REACH : 48;
            primary = GarouCombatSystem.assistedTarget(player, reach).or(() -> rayTarget(player, reach));
        }
        if (!rested(player, techniqueId)) return;
        var activation = OnePunchRuntime.POWERS.activate(state, techniqueId, context(player, state, primary, captured),
                new MinecraftExecutionSink(player));
        if (activation instanceof com.onepunchcrafts.api.ability.Ability.Activation.Scheduled
                || activation instanceof com.onepunchcrafts.api.ability.Ability.Activation.Instant) {
            tire(player, techniqueId);
            chain(player, techniqueId);
        }
        if (activation instanceof com.onepunchcrafts.api.ability.Ability.Activation.Scheduled)
            GarouCombatSystem.afterAttack(player);
        if (activation instanceof com.onepunchcrafts.api.ability.Ability.Activation.Rejected rejected
                && "ability_recharging".equals(rejected.reason())) {
            long left = state.abilities().readyAt(techniqueId) - player.serverLevel().getGameTime();
            player.displayClientMessage(net.minecraft.network.chat.Component.translatable("technique.recharging",
                    String.format(java.util.Locale.ROOT, "%.1f", Math.max(0, left) / 20.0)), true);
        }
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
        GarouCombatSystem.tick(player);
    }

    private static AbilityContext context(ServerPlayer player, PowerState state, Optional<LivingEntity> target,
                                          List<String> captured) {
        return context(player, state, target, captured, Map.of());
    }

    private static AbilityContext context(ServerPlayer player, PowerState state, Optional<LivingEntity> target,
                                          List<String> captured, Map<String, Double> extra) {
        Vec3 look = player.getLookAngle();
        Map<String, Double> parameters = new java.util.HashMap<>(Map.of(
                "origin_x", player.getX(), "origin_y", player.getY(), "origin_z", player.getZ(),
                "look_x", look.x, "look_y", look.y, "look_z", look.z,
                // techniques never recharge in creative, where they are tried out
                AbilityContext.IGNORE_RECHARGE, player.isCreative() ? 1.0 : 0.0));
        parameters.putAll(extra);
        return new AbilityContext(player.getStringUUID(), player.serverLevel().getGameTime(),
                target.map(Entity::getStringUUID), captured, state.powerSetId(), parameters);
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
                || technique.equals(GarouContent.NUCLEAR_FISSION)
                || technique.equals(GarouContent.NUCLEAR_GRAVITY_KNUCKLE) || technique.equals(GarouContent.PORTAL_STRIKE)
                || technique.equals(GarouContent.PORTAL_COMBO) || technique.equals(GarouContent.COSMIC_CALAMITY);
    }
}
