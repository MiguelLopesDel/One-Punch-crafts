package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.OnePunchCrafts;
import com.onepunchcrafts.runtime.balance.AttributeBounds;
import net.darkhax.attributefix.mixin.AccessorRangedAttribute;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraftforge.common.ForgeMod;

/**
 * Ensures Minecraft attribute bounds can represent the domain's absolute
 * values. AttributeFix is a hard dependency and loads first (mods.toml orders
 * us AFTER it); this runs on {@code FMLLoadCompleteEvent} and raises every cap
 * the mod pushes past the vanilla/Forge ceiling, so no AttributeFix config
 * needs to be edited by hand. Existing (possibly larger) values are preserved.
 */
public final class MinecraftAttributeScale {
    private MinecraftAttributeScale() {}

    public static void applyRequiredBounds() {
        // values in AttributeBounds: the largest health and damage scales of the mod's characters
        ensureMaximum(Attributes.MAX_HEALTH, AttributeBounds.maxHealth(), "minecraft:generic.max_health");
        ensureMaximum(Attributes.ATTACK_DAMAGE, AttributeBounds.ATTACK_DAMAGE, "minecraft:generic.attack_damage");
        ensureMaximum(Attributes.ATTACK_KNOCKBACK, AttributeBounds.ATTACK_KNOCKBACK, "minecraft:generic.attack_knockback");
        ensureMaximum(Attributes.KNOCKBACK_RESISTANCE, AttributeBounds.KNOCKBACK_RESISTANCE, "minecraft:generic.knockback_resistance");
        ensureMaximum(ForgeMod.ENTITY_GRAVITY.get(), AttributeBounds.ENTITY_GRAVITY, "forge:entity_gravity");
        ensureMaximum(ForgeMod.SWIM_SPEED.get(), AttributeBounds.SWIM_SPEED, "forge:swim_speed");
        // one line every start, raised or not, so a player's log shows the caps actually in force
        OnePunchCrafts.LOGGER.info("OnePunchCrafts attribute caps: max_health={}, attack_damage={}, knockback_resistance={}",
                ((RangedAttribute) Attributes.MAX_HEALTH).getMaxValue(), ((RangedAttribute) Attributes.ATTACK_DAMAGE).getMaxValue(),
                ((RangedAttribute) Attributes.KNOCKBACK_RESISTANCE).getMaxValue());
    }

    static double requiredMaximum(double configuredMaximum, double domainMaximum) {
        return Math.max(configuredMaximum, domainMaximum);
    }

    private static void ensureMaximum(Attribute attribute, double domainMaximum, String id) {
        if (!(attribute instanceof RangedAttribute ranged)) return;
        double configuredMaximum = ranged.getMaxValue();
        double requiredMaximum = requiredMaximum(configuredMaximum, domainMaximum);
        if (requiredMaximum == configuredMaximum) return;

        ((AccessorRangedAttribute) ranged).attributefix$setMaxValue(requiredMaximum);
        OnePunchCrafts.LOGGER.info("Raised {} maximum from {} to {} for OnePunchCrafts domain scale.",
                id, configuredMaximum, requiredMaximum);
    }
}
