package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Minecraft projection for Garou's physical progression and independent cosmic form. */
public final class GarouMinecraftSystem {
    private GarouMinecraftSystem() {}

    public static void clear(ServerPlayer player) {
        GarouPhysicality.clear(player);
        GarouCombatSystem.clear(player);
        GarouMonsterization.clear(player);
    }

    public static void tick(ServerPlayer player) {
        var state = HelpUtility.getSkillData(player).getPowerState();
        if (!state.powerSetId().equals(GarouContent.POWER_SET)) return;

        if (GarouContent.DEFERRED_TECHNIQUES.contains(GarouContent.OPPONENT_MODE)
                && (state.tags().contains(GarouContent.TAG_MODE) || state.tags().contains(GarouContent.TAG_MODE_SAITAMA))) {
            // Remove a previously saved prototype buff along with its disabled wheel entry.
            while (state.tags().contains(GarouContent.TAG_MODE)) state.tags().remove(GarouContent.TAG_MODE);
            while (state.tags().contains(GarouContent.TAG_MODE_SAITAMA)) state.tags().remove(GarouContent.TAG_MODE_SAITAMA);
            com.onepunchcrafts.network.NetworkRegister.sendToPlayer(player,
                    new com.onepunchcrafts.network.packet.PowerStateSnapshotPacket(PowerStateCodec.encode(state)));
        }

        GarouMonsterization.tick(player);
        GarouCosmicAwakening.tick(player);
        GarouVitality.tick(player);
        GarouPhysicality.tick(player);
        int stage = GarouMonsterization.stage(player);
        boolean cosmic = state.tags().contains(GarouContent.TAG_COSMIC);
        boolean saitamaMode = state.tags().contains(GarouContent.TAG_MODE_SAITAMA);
        boolean ascending = state.tags().contains(GarouContent.TAG_ASCENDING);
        // a change of form keeps the same share of life: no free heal, no sudden near-death
        double oldMax = player.getMaxHealth();
        set(player, Attributes.MAX_HEALTH, cosmic ? com.onepunchcrafts.runtime.combat.GarouMonsterizationRules.COSMIC_HEALTH
                : com.onepunchcrafts.runtime.combat.GarouMonsterizationRules.health(stage));
        if (player.getMaxHealth() != oldMax && player.isAlive())
            player.setHealth((float) com.onepunchcrafts.runtime.combat.GarouMonsterizationRules.rescaledHealth(
                    player.getHealth(), oldMax, player.getMaxHealth()));
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        // Rooted for the ascension: walking is zeroed here, jumping and turning by the caster's client.
        set(player, Attributes.MOVEMENT_SPEED, ascending ? 0 : cosmic ? 0.55 : com.onepunchcrafts.runtime.combat.GarouMonsterizationRules.speed(stage));
        if (ascending) player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
        set(player, Attributes.ATTACK_SPEED, cosmic ? (saitamaMode ? 25 : 22) : com.onepunchcrafts.runtime.combat.GarouMonsterizationRules.attackSpeed(stage));
        set(player, Attributes.KNOCKBACK_RESISTANCE, cosmic ? 0.9 : com.onepunchcrafts.runtime.combat.GarouMonsterizationRules.stability(stage));
        // Creative follows Boros' testing contract: forms can be exercised
        // repeatedly without waiting for the resource to refill.
        if (player.isCreative()) state.resources().add(GarouContent.ENERGY,
                state.resources().maximum(GarouContent.ENERGY) - state.resources().current(GarouContent.ENERGY));
        if (cosmic && player.tickCount % 10 == 0) {
            player.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.END_ROD,
                    player.getX(), player.getEyeY(), player.getZ(), 3, 0.4, 0.7, 0.4, 0.01);
        }
        // Persistent forms need a low-frequency refresh for players who enter
        // the area after the activation VFX. This is one semantic packet every
        // four seconds, not a particle stream from the server.
        if (cosmic && player.tickCount % 80 == 0)
            GarouVfxPacket.broadcast(player.serverLevel(), new GarouVfxPacket(player.getId(), player.position(),
                    player.getLookAngle(), 1, GarouVfxPacket.COSMIC_AURA, 100));
    }

    private static void set(ServerPlayer player, Attribute attribute, double value) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null && Double.compare(instance.getBaseValue(), value) != 0) instance.setBaseValue(value);
    }
}
