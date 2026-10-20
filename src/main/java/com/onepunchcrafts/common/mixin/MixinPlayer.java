package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.minecraft.MinecraftPowerDispatcher;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class MixinPlayer {
    /** Keep the original attack body available to Forge and other mods' injectors. */
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void onepunchcrafts$primaryAttack(Entity target, CallbackInfo ci) {
        if ((Object) this instanceof ServerPlayer player
                && MinecraftPowerDispatcher.primaryAttack(player, target)) {
            ci.cancel();
        }
    }

    /** Preserve suppression of damage indicators without copying the attack method. */
    @Redirect(method = "attack", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerLevel;sendParticles(Lnet/minecraft/core/particles/ParticleOptions;DDDIDDDD)I"),
            require = 0)
    private <T extends ParticleOptions> int onepunchcrafts$suppressDamageIndicators(
            ServerLevel level, T particle, double x, double y, double z,
            int count, double offsetX, double offsetY, double offsetZ, double speed) {
        if (particle == ParticleTypes.DAMAGE_INDICATOR) return 0;
        return level.sendParticles(particle, x, y, z, count, offsetX, offsetY, offsetZ, speed);
    }
}
