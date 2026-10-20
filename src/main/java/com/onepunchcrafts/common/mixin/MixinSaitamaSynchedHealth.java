package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.minecraft.SaitamaHealthGuard;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** The three-argument setter also receives all calls from the two-argument overload. */
@Mixin(SynchedEntityData.class)
public abstract class MixinSaitamaSynchedHealth {
    @Shadow @Final private Entity entity;

    @ModifyVariable(method="set(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;Z)V",
            at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Object onePunchCrafts$protectHealthData(Object value,EntityDataAccessor<?> key,Object original,boolean force) {
        if(entity instanceof ServerPlayer player && key.equals(LivingEntityHealthAccessor.onePunchCrafts$healthData())
                && value instanceof Float health && SaitamaHealthGuard.protects(player))
            return SaitamaHealthGuard.protectWrite(player,health);
        return value;
    }
}
