package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Minecraft projection for Garou's temporary forms. The combat rules remain in the power runtime. */
public final class GarouMinecraftSystem {
    private GarouMinecraftSystem() {}

    public static void clear(ServerPlayer player) {
        // Garou currently owns no transient client or movement state.
    }

    public static void tick(ServerPlayer player) {
        var state = HelpUtility.getSkillData(player).getPowerState();
        if (!state.powerSetId().equals(GarouContent.POWER_SET)) return;

        boolean cosmic = state.tags().contains(GarouContent.TAG_COSMIC);
        boolean monster = state.tags().contains(GarouContent.TAG_MONSTER);
        boolean adapted = state.tags().contains(GarouContent.TAG_ADAPTED);
        boolean saitamaMode = state.tags().contains(GarouContent.TAG_MODE_SAITAMA);
        boolean ascending = state.tags().contains(GarouContent.TAG_ASCENDING);
        set(player, Attributes.MAX_HEALTH, cosmic ? 800 : monster ? 300 : 100);
        if (player.getHealth() > player.getMaxHealth()) player.setHealth(player.getMaxHealth());
        // Rooted for the ascension: walking is zeroed here, jumping and turning by the caster's client.
        set(player, Attributes.MOVEMENT_SPEED, ascending ? 0 : cosmic ? 0.24 : monster ? 0.19 : 0.145);
        if (ascending) player.setDeltaMovement(0, Math.min(0, player.getDeltaMovement().y), 0);
        set(player, Attributes.ATTACK_SPEED, cosmic ? (saitamaMode ? 25 : 22) : monster ? 16 : 12);
        set(player, Attributes.KNOCKBACK_RESISTANCE, cosmic ? 0.9 : monster ? 0.55 : adapted ? 0.3 : 0.1);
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
