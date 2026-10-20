package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.common.nuclear.LoadedRay;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.Comparator;
import java.util.Optional;

/** Select the first entity intersected by the crosshair ray, stopping at world collision. */
public final class QuickBackstabTargeting {
    private static boolean valid(ServerPlayer player,LivingEntity target) {
        return target!=player && target.isAlive() && !target.isSpectator() && target.isPickable()
                && !player.isAlliedTo(target);
    }
    private static Vec3 nearest(AABB box,Vec3 point) {
        return new Vec3(Math.max(box.minX,Math.min(box.maxX,point.x)),
                Math.max(box.minY,Math.min(box.maxY,point.y)),Math.max(box.minZ,Math.min(box.maxZ,point.z)));
    }
    public static boolean visible(ServerPlayer player,LivingEntity target) {
        Vec3 start=player.getEyePosition(),point=nearest(target.getBoundingBox().deflate(.001),start);
        return !LoadedRay.blocked(player.serverLevel(),new ClipContext(start,point,
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
    }
    public static Optional<LivingEntity> select(ServerPlayer player,double range) {
        Vec3 start=player.getEyePosition(),look=player.getLookAngle();
        Vec3 end=LoadedRay.reach(player.serverLevel(),new ClipContext(start,start.add(look.scale(range)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player));
        return player.serverLevel().getEntitiesOfClass(LivingEntity.class,new AABB(start,end).inflate(.3),e->valid(player,e))
                .stream().filter(e->e.getBoundingBox().inflate(e.getPickRadius()).contains(start)
                        || e.getBoundingBox().inflate(e.getPickRadius()).clip(start,end).isPresent())
                .filter(e->visible(player,e))
                .min(Comparator.comparingDouble(e->e.getBoundingBox().inflate(e.getPickRadius()).clip(start,end)
                        .map(start::distanceToSqr).orElse(0.0)));
    }
    private QuickBackstabTargeting() {}
}
