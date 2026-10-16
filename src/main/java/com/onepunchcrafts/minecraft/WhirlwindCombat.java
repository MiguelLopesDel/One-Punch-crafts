package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.api.ability.Timeline;
import com.onepunchcrafts.network.packet.GarouVfxPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Local cutting planes, not radial damage or long-range wind projectiles. */
public final class WhirlwindCombat {
    private WhirlwindCombat() {}

    public static void sweep(ServerPlayer actor, Timeline.Command.StrikeSweep sweep, Consumer<String> strike) {
        Vec3 origin = actor.getEyePosition().add(0, -0.3, 0);
        Vec3 forward = actor.getLookAngle().normalize();
        Vec3 right = forward.cross(new Vec3(0, 1, 0)).normalize();
        if (right.lengthSqr() < 1e-6) right = new Vec3(1, 0, 0);
        Vec3 up = right.cross(forward).normalize();
        double angle = Math.toRadians(sweep.rollDegrees());
        Vec3 across = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
        Vec3 normal = up.scale(Math.cos(angle)).subtract(right.scale(Math.sin(angle)));
        int style = sweep.rollDegrees() < -1 ? GarouVfxPacket.WIND_SLASH_LEFT
                : sweep.rollDegrees() > 1 ? GarouVfxPacket.WIND_SLASH_RIGHT : GarouVfxPacket.WIND_SLASH_LEVEL;
        GarouVfxPacket.broadcast(actor.serverLevel(), new GarouVfxPacket(actor.getId(), origin,
                forward, (float) sweep.range(), style, 4));
        AABB bounds = new AABB(origin, origin.add(forward.scale(sweep.range()))).inflate(sweep.halfWidth() + 1);
        for (Entity entity : actor.serverLevel().getEntities(actor, bounds, Entity::isAlive)) {
            if (actor.isAlliedTo(entity) || !intersects(entity.getBoundingBox(), origin, forward, across, normal, sweep)) continue;
            Vec3 contact = entity.getBoundingBox().getCenter();
            if (!visible(actor, origin, contact)) continue;
            if (entity instanceof LivingEntity living) {
                if (living.isSpectator() || living instanceof Player player && (player.isCreative() || !actor.canHarmPlayer(player))) continue;
                strike.accept(living.getStringUUID());
            } else if (entity instanceof AbstractArrow arrow && !(arrow instanceof ThrownTrident)) {
                if (arrow.getType() != EntityType.ARROW && arrow.getType() != EntityType.SPECTRAL_ARROW) continue;
                Entity owner = arrow.getOwner();
                // Preserve weapons, allied ammunition and non-arrow abilities from other mods.
                if (arrow.getDeltaMovement().lengthSqr() < 0.01 || owner == actor
                        || owner != null && actor.isAlliedTo(owner)) continue;
                if (owner instanceof Player player && !actor.canHarmPlayer(player)) continue;
                arrow.discard();
            }
        }
    }

    private static boolean intersects(AABB box, Vec3 origin, Vec3 forward, Vec3 across, Vec3 normal,
                                      Timeline.Command.StrikeSweep sweep) {
        Vec3 center = box.getCenter().subtract(origin);
        double along = center.dot(forward);
        double forwardExtent = extent(box, forward);
        double halfWidth = Math.min(sweep.halfWidth(), 0.35 + Math.max(0, along) * 0.28);
        return along >= 0 && along - forwardExtent <= sweep.range()
                && Math.abs(center.dot(across)) <= halfWidth + extent(box, across)
                && Math.abs(center.dot(normal)) <= sweep.halfThickness() + extent(box, normal);
    }

    private static double extent(AABB box, Vec3 axis) {
        return (Math.abs(axis.x) * box.getXsize() + Math.abs(axis.y) * box.getYsize()
                + Math.abs(axis.z) * box.getZsize()) * 0.5;
    }

    private static boolean visible(ServerPlayer actor, Vec3 origin, Vec3 contact) {
        if (!GarouCombatSystem.loadedArea(actor.serverLevel(), BlockPos.containing(origin), BlockPos.containing(contact))) return false;
        return actor.serverLevel().clip(new ClipContext(origin, contact, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, actor)).getType() != HitResult.Type.BLOCK;
    }
}
