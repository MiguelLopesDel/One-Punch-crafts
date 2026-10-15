package com.onepunchcrafts.common.effect;

import com.onepunchcrafts.common.damage.DamagesRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;

/**
 * Radiation sickness, for whoever lives through a nuclear blast: once a second it takes a share of
 * the victim's maximum health, a share that grows as the sickness runs its course, so it works the
 * same on a cow and on the mod's giants, and left alone it can kill. Milk cures it, as it does any
 * effect.
 */
public final class RadiationEffect extends MobEffect {
    /** How long the sickness lasts, in ticks. */
    public static final int DURATION = 90 * 20;
    /** The share of maximum health it takes each second, at the start and at the end. */
    static final float FIRST_SHARE = 0.004f;
    static final float LAST_SHARE = 0.03f;

    public RadiationEffect() {
        super(MobEffectCategory.HARMFUL, 0x7CFF3A);
    }

    /** The share of maximum health taken this second, `remaining` ticks before the sickness would end. */
    public static float share(int remaining, int amplifier) {
        float progress = 1 - Math.max(0, Math.min(1, remaining / (float) DURATION));
        // slow at first, then worse and worse
        float share = FIRST_SHARE + (LAST_SHARE - FIRST_SHARE) * progress * progress;
        return share * (1 + amplifier);
    }

    @Override
    public void applyEffectTick(LivingEntity entity, int amplifier) {
        if (entity.level().isClientSide) return;
        MobEffectInstance instance = entity.getEffect(this);
        int remaining = instance == null ? 0 : instance.getDuration();
        float damage = entity.getMaxHealth() * share(remaining, amplifier);
        DamageSource source = new DamageSource(entity.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DamagesRegistry.RADIATION));
        entity.hurt(source, damage);
    }

    @Override
    public boolean isDurationEffectTick(int duration, int amplifier) {
        return duration % 20 == 0;
    }
}
