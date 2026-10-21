package com.onepunchcrafts.runtime.balance;

import com.onepunchcrafts.runtime.combat.BorosMitigationInterceptor;
import com.onepunchcrafts.runtime.combat.BorosNpcRules;
import com.onepunchcrafts.runtime.combat.GarouMonsterizationRules;

import java.util.stream.DoubleStream;

/**
 * The largest attribute values the mod's characters take. AttributeFix caps every attribute at a
 * configured maximum (a million health by default) and clamps anything above it silently: a Boros
 * with 2.5 billion health would be left with a million. MinecraftAttributeScale raises those caps to
 * these values when the game loads, for everyone, with no configuration by hand. Any new health or
 * damage scale must be listed here (AttributeBoundsTest checks the known ones).
 */
public final class AttributeBounds {
    private AttributeBounds() {}

    /** Every maximum health a character of the mod can have. */
    public static double[] healths() {
        return DoubleStream.concat(
                DoubleStream.of(BorosMitigationInterceptor.MAX_HEALTH, BorosNpcRules.HEALTH, GarouMonsterizationRules.COSMIC_HEALTH),
                java.util.stream.IntStream.rangeClosed(0, 4).mapToDouble(GarouMonsterizationRules::health)).toArray();
    }

    public static double maxHealth() {
        return DoubleStream.of(healths()).max().orElseThrow();
    }

    /** Boros' attribute-based melee: 100k base, up to eight times in his strongest form. */
    public static final double ATTACK_DAMAGE = 10_000_000.0;
    /** Saitama/Boros adjustable knockback (up to 500, times Boros' form scale). */
    public static final double ATTACK_KNOCKBACK = 5_000.0;
    /** Knockback resistance dialled up to 500 (vanilla's ceiling is 1). */
    public static final double KNOCKBACK_RESISTANCE = 512.0;
    /** Saitama's weight as Forge gravity (weight / 10, up to 50; Forge's cap is 8). */
    public static final double ENTITY_GRAVITY = 64.0;
    /** Boros' swim speed (up to 500, times his form scale; Forge's cap is 1024). */
    public static final double SWIM_SPEED = 5_000.0;
}
