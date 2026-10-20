package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.minecraft.SaitamaHealthGuard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Stop direct death calls before inventory, statistics and death packets are processed. */
@Mixin(ServerPlayer.class)
public abstract class MixinSaitamaDirectDeath {
    @Inject(method = "die", at = @At("HEAD"), cancellable = true)
    private void onepunchcrafts$preventDirectDeath(DamageSource source, CallbackInfo ci) {
        ServerPlayer player = (ServerPlayer) (Object) this;
        if (SaitamaHealthGuard.protects(player)) {
            SaitamaHealthGuard.maintain(player);
            ci.cancel();
        }
    }
}
