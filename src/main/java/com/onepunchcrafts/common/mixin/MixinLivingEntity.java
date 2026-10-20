package com.onepunchcrafts.common.mixin;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Earliest VanillaInbound Seam for runtime-owned targets; no EventBus ordering race. */
@Mixin(LivingEntity.class)
public abstract class MixinLivingEntity {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void onePunchCrafts$powerTargetPolicy(DamageSource source, float amount,
                                                CallbackInfoReturnable<Boolean> callback) {
        if (com.onepunchcrafts.minecraft.SaitamaHealthGuard.protects((LivingEntity)(Object)this)) {
            callback.setReturnValue(false);
        }
    }

    @ModifyVariable(method="setHealth",at=@At("HEAD"),argsOnly=true)
    private float onePunchCrafts$protectDirectHealth(float health) {
        return (Object)this instanceof ServerPlayer player
                && com.onepunchcrafts.minecraft.SaitamaHealthGuard.protects(player)
                ? com.onepunchcrafts.minecraft.SaitamaHealthGuard.protectWrite(player,health) : health;
    }
}
