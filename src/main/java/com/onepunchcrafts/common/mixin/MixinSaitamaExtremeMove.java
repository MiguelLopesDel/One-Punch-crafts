package com.onepunchcrafts.common.mixin;

import com.onepunchcrafts.minecraft.SaitamaExtremeSpeedSystem;
import com.onepunchcrafts.runtime.combat.SaitamaTraversalMath;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Entity.class)
public abstract class MixinSaitamaExtremeMove {
    @ModifyVariable(method="move",at=@At("HEAD"),argsOnly=true)
    private Vec3 onePunchCrafts$prepareExtremeMove(Vec3 motion,MoverType type,Vec3 original) {
        if(!((Object)this instanceof Player p) || !SaitamaExtremeSpeedSystem.active(p)
                || type!=MoverType.SELF && type!=MoverType.PLAYER)return motion;
        double[] limited=SaitamaTraversalMath.limit(motion.x,motion.y,motion.z);
        Vec3 result=new Vec3(limited[0],limited[1],limited[2]);
        if(result.subtract(motion).lengthSqr()>0.000001)p.setDeltaMovement(result);
        if(p instanceof ServerPlayer server)SaitamaExtremeSpeedSystem.prepareMotion(server,result);
        return result;
    }
}
