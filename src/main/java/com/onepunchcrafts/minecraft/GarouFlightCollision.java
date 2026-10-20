package com.onepunchcrafts.minecraft;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Identical client/server swept flight collision, with no synchronous chunk requests. */
public final class GarouFlightCollision {
    private GarouFlightCollision() {}

    public static boolean environmentAllows(Player player) {
        return !player.isSpectator() && !player.isPassenger() && !player.isFallFlying()
                && !player.isInWaterOrBubble() && !player.isInLava() && !player.onClimbable();
    }

    public static Vec3 clip(Player player, Vec3 requested) {
        return clip(player,requested,true);
    }

    public static Vec3 clip(Player player, Vec3 requested, boolean slide) {
        double length=requested.length();
        if(!Double.isFinite(length) || length>128) return Vec3.ZERO;
        if(length<1e-8) return Vec3.ZERO;
        AABB box=player.getBoundingBox();
        if(!slide) {
            Vec3 allowed=Vec3.ZERO;
            int steps=Math.max(1,(int)Math.ceil(length/.2));
            for(int i=1;i<=steps;i++) {
                Vec3 next=requested.scale(i/(double)steps);
                AABB nextBox=box.move(next).deflate(.001);
                if(!loaded(player,nextBox) || !player.level().getWorldBorder().isWithinBounds(nextBox)
                        || !player.level().noCollision(player,nextBox)) break;
                allowed=next;
            }
            return allowed;
        }
        Vec3 candidate=requested;
        if(!loaded(player,box.expandTowards(requested).inflate(.001))) {
            candidate=Vec3.ZERO;
            int steps=Math.max(1,(int)Math.ceil(length/.2));
            for(int i=1;i<=steps;i++) {
                Vec3 next=requested.scale(i/(double)steps);
                if(!loaded(player,box.expandTowards(next).inflate(.001))) break;
                candidate=next;
            }
        }
        if(candidate.lengthSqr()<1e-8) return Vec3.ZERO;
        // Vanilla's shape sweep clips each axis, so walls stop penetration without cancelling
        // a safe climb or lateral movement. It also handles slabs, fences and the world border.
        return Entity.collideBoundingBox(player,candidate,box,player.level(),
                player.level().getEntityCollisions(player,box.expandTowards(candidate)));
    }

    /** Check a predicted passage without reading shapes from missing chunks. */
    public static boolean loadedPath(Player player, Vec3 motion) {
        AABB swept = player.getBoundingBox().expandTowards(motion).inflate(.001);
        return player.level().getWorldBorder().isWithinBounds(swept) && loaded(player, swept);
    }

    private static boolean loaded(Player player,AABB box) {
        int firstX=BlockPos.containing(box.minX-1,0,0).getX()>>4;
        int lastX=BlockPos.containing(box.maxX+1,0,0).getX()>>4;
        int firstZ=BlockPos.containing(0,0,box.minZ-1).getZ()>>4;
        int lastZ=BlockPos.containing(0,0,box.maxZ+1).getZ()>>4;
        for(int x=firstX;x<=lastX;x++)for(int z=firstZ;z<=lastZ;z++) {
            boolean present=player.level() instanceof ServerLevel server
                    ?server.getChunkSource().getChunkNow(x,z)!=null:player.level().hasChunk(x,z);
            if(!present)return false;
        }
        return true;
    }
}
