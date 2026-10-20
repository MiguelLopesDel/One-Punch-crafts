package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.common.entity.BorosEntity;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.BorosFlightVfxPacket;
import com.onepunchcrafts.runtime.combat.BorosTerrainSweep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.WeakHashMap;

/** The existing swept propulsion algorithm with a mob-griefing-aware, loaded-only adapter. */
public final class BorosNpcTerrain implements BorosTerrainSweep.World {
    private static final java.util.Map<Integer,java.util.List<BlockPos>> IMPACT_OFFSETS=new java.util.concurrent.ConcurrentHashMap<>();

    private record Budget(long tick, int used) {}
    private static final WeakHashMap<ServerLevel, Budget> BUDGETS = new WeakHashMap<>();
    private final BorosEntity owner;
    private final ServerLevel level;
    private double supportY=Double.NEGATIVE_INFINITY;
    private final List<BlockPos> debris = new ArrayList<>();
    private final LinkedHashSet<BlockPos> hot = new LinkedHashSet<>();
    private BorosNpcTerrain(BorosEntity owner) { this.owner = owner; this.level = (ServerLevel) owner.level(); }

    private BlockState loaded(BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return null;
        for (int x = (pos.getX()-1)>>4; x <= (pos.getX()+1)>>4; x++)
            for (int z = (pos.getZ()-1)>>4; z <= (pos.getZ()+1)>>4; z++)
                if (level.getChunkSource().getChunkNow(x,z) == null) return null;
        return level.getChunkSource().getChunkNow(pos.getX()>>4, pos.getZ()>>4).getBlockState(pos);
    }
    @Override public BorosTerrainSweep.Kind kind(BorosTerrainSweep.Cell cell) {
        BlockPos pos = new BlockPos(cell.x(),cell.y(),cell.z());
        if (level.isOutsideBuildHeight(pos)) return BorosTerrainSweep.Kind.AIR;
        BlockState state = loaded(pos);
        if (state == null) return BorosTerrainSweep.Kind.UNLOADED;
        var shape=state.getCollisionShape(level,pos);
        if (shape.isEmpty()) return BorosTerrainSweep.Kind.AIR;
        if (pos.getY()+shape.max(Direction.Axis.Y)<=supportY) return BorosTerrainSweep.Kind.PROTECTED;
        if (state.hasBlockEntity() || state.getDestroySpeed(level,pos) < 0 || !level.getWorldBorder().isWithinBounds(pos))
            return BorosTerrainSweep.Kind.PROTECTED;
        return BorosTerrainSweep.Kind.SOLID;
    }
    @Override public boolean breakBlock(BorosTerrainSweep.Cell cell) {
        BlockPos pos = new BlockPos(cell.x(),cell.y(),cell.z());
        BlockState state = loaded(pos);
        if (state == null || kind(cell) != BorosTerrainSweep.Kind.SOLID
                || !state.canEntityDestroy(level,pos,owner) || !ForgeEventFactory.onEntityDestroyBlock(owner,pos,state)) return false;
        // Native no-drop destruction semantics, with batched audio instead of event 2001 per block.
        if(!level.setBlock(pos,state.getFluidState().createLegacyBlock(),3))return false;
        level.gameEvent(net.minecraft.world.level.gameevent.GameEvent.BLOCK_DESTROY,pos,
                net.minecraft.world.level.gameevent.GameEvent.Context.of(owner,state));
        if (debris.size() < 12) debris.add(pos);
        for (Direction direction : Direction.values()) {
            BlockPos neighbor = pos.relative(direction);
            BlockState near = loaded(neighbor);
            if (near != null && !near.isAir() && hot.size() < 96) hot.add(neighbor);
        }
        return true;
    }
    @Override public boolean collides(BorosTerrainSweep.Box body) {
        return !level.noCollision(owner,new AABB(body.minX(),body.minY(),body.minZ(),body.maxX(),body.maxY(),body.maxZ()).deflate(.001));
    }
    public static boolean loadedArea(Entity entity, AABB box) {
        ServerLevel level = (ServerLevel) entity.level();
        if(box.minY<level.getMinBuildHeight() || box.maxY>level.getMaxBuildHeight())return false;
        for (int x = BlockPos.containing(box.minX-1,0,0).getX()>>4; x <= BlockPos.containing(box.maxX+1,0,0).getX()>>4; x++)
            for (int z = BlockPos.containing(0,0,box.minZ-1).getZ()>>4; z <= BlockPos.containing(0,0,box.maxZ+1).getZ()>>4; z++)
                if (level.getChunkSource().getChunkNow(x,z) == null) return false;
        return level.getWorldBorder().isWithinBounds(box);
    }
    public static Vec3 prepare(BorosEntity owner, Vec3 requested) {
        ServerLevel level = (ServerLevel) owner.level();
        if (!Double.isFinite(requested.lengthSqr()) || requested.lengthSqr() > 64*64) return Vec3.ZERO;
        BorosNpcTerrain adapter = new BorosNpcTerrain(owner);
        adapter.supportY=com.onepunchcrafts.runtime.combat.BorosNpcGrounding.supportY(owner.getY());
        long now = level.getGameTime();
        boolean grief = ForgeEventFactory.getMobGriefingEvent(level,owner);
        if (grief && requested.horizontalDistanceSqr() > .04 && (owner.form()==2 || owner.flying()
                || owner.action()==com.onepunchcrafts.runtime.combat.BorosNpcRules.Action.DASH
                || owner.action()==com.onepunchcrafts.runtime.combat.BorosNpcRules.Action.RUSH)) {
            Budget old = BUDGETS.get(level);
            int used = old != null && old.tick == now ? old.used : 0;
            int available = Math.max(0,1024-used);
            AABB b = owner.getBoundingBox();
            var result = BorosTerrainSweep.clear(adapter,new BorosTerrainSweep.Box(b.minX,b.minY,b.minZ,b.maxX,b.maxY,b.maxZ),
                    requested.x,owner.flying()?requested.y:0,requested.z,owner.form(),Math.min(owner.form()==2?640:384,available),Math.min(128,Math.max(0,available-(owner.form()==2?640:384))),now);
            BUDGETS.put(level,new Budget(now,used+result.coreAttempts()+result.wakeAttempts()));
            BorosNpcAudio.destruction(owner,owner.position().add(requested),result.coreBroken()+result.wakeBroken(),false);
        }
        Vec3 allowed = Vec3.ZERO;
        int steps = Math.max(1,(int)Math.ceil(requested.length()/.2));
        // Minecraft resolves vertical and horizontal axes separately. A straight-ray
        // rejection freezes flight against a floor even when horizontal travel is clear.
        Vec3 loadedMotion=Vec3.ZERO;
        for(int i=1;i<=steps;i++) {
            Vec3 next=requested.scale(i/(double)steps);
            if(!loadedArea(owner,owner.getBoundingBox().expandTowards(next).inflate(.001)))break;
            loadedMotion=next;
        }
        allowed=Entity.collideBoundingBox(owner,loadedMotion,owner.getBoundingBox(),level,
                level.getEntityCollisions(owner,owner.getBoundingBox().expandTowards(loadedMotion)));
        if (owner.tickCount%3==0) {
            NetworkRegister.sendToNearby(level,owner.position(),192,new BorosFlightVfxPacket(owner.getId(),
                    owner.position().add(0,owner.getBbHeight()*.5,0),allowed,(float)allowed.length(),owner.form(),
                    owner.flying(),owner.position(),List.copyOf(adapter.hot),adapter.debris));
            BlockPos water = BlockPos.containing(owner.position().add(allowed));
            BlockState state=adapter.loaded(water);
            if (state!=null && state.getFluidState().is(FluidTags.WATER) && allowed.lengthSqr()>1 && owner.tickCount%9==0)
                level.playSound(null,water,SoundEvents.FIRE_EXTINGUISH,SoundSource.HOSTILE,.8f,1.2f);
        }
        return new Vec3(allowed.x,com.onepunchcrafts.runtime.combat.BorosNpcGrounding.movementY(
                owner.flying(),loadedMotion.y,allowed.y),allowed.z);
    }
    public record DriveStep(Vec3 motion,int broken) {}
    /** Short swept steps share the world budget; neither collision nor chunks are skipped. */
    public static DriveStep driveStep(BorosEntity owner,AABB body,Vec3 requested) {
        ServerLevel level=(ServerLevel)owner.level();
        if(!Double.isFinite(requested.lengthSqr()) || requested.lengthSqr()>25.001
                || !loadedArea(owner,body.expandTowards(requested).inflate(.2)))return new DriveStep(Vec3.ZERO,0);
        BorosNpcTerrain adapter=new BorosNpcTerrain(owner);int broken=0;
        long now=level.getGameTime();Budget old=BUDGETS.get(level);
        int used=old!=null && old.tick==now?old.used:0;
        if(ForgeEventFactory.getMobGriefingEvent(level,owner)) {
            var result=BorosTerrainSweep.clear(adapter,new BorosTerrainSweep.Box(body.minX,body.minY,body.minZ,body.maxX,body.maxY,body.maxZ),
                    requested.x,requested.y,requested.z,owner.form(),Math.max(0,1024-used),0,now);
            broken=result.coreBroken();BUDGETS.put(level,new Budget(now,used+result.coreAttempts()));
        }
        BorosNpcAudio.destruction(owner,owner.position().add(requested),broken,false);
        if(!level.noCollision(owner,body.deflate(.001)))return new DriveStep(Vec3.ZERO,broken);
        Vec3 allowed=Entity.collideBoundingBox(owner,requested,body,level,level.getEntityCollisions(owner,body.expandTowards(requested)));
        return new DriveStep(allowed,broken);
    }
    public record ThrowStep(Vec3 motion,int broken,List<BlockPos> debris) {}
    /** Clears a broad swept corridor before native victim collision, within the shared budget. */
    public static ThrowStep prepareThrow(BorosEntity owner,net.minecraft.world.entity.LivingEntity victim,Vec3 velocity) {
        ServerLevel level=(ServerLevel)owner.level();AABB box=victim.getBoundingBox();
        if(!Double.isFinite(velocity.lengthSqr()) || velocity.lengthSqr()>100
                || !loadedArea(owner,box.expandTowards(velocity.scale(1.5)).inflate(.5,.25,.5)))
            return new ThrowStep(Vec3.ZERO,0,List.of());
        Budget old=BUDGETS.get(level);long now=level.getGameTime();int used=old!=null && old.tick==now?old.used:0,broken=0;
        BorosNpcTerrain adapter=new BorosNpcTerrain(owner);
        if(ForgeEventFactory.getMobGriefingEvent(level,owner)) {
            AABB corridor=box.inflate(.4,.2,.4);
            var result=BorosTerrainSweep.clear(adapter,new BorosTerrainSweep.Box(corridor.minX,corridor.minY,corridor.minZ,corridor.maxX,corridor.maxY,corridor.maxZ),
                    velocity.x*1.5,velocity.y*1.5,velocity.z*1.5,owner.form(),Math.min(512,Math.max(0,1024-used)),0,now);
            broken=result.coreBroken();BUDGETS.put(level,new Budget(now,used+result.coreAttempts()));
        }
        Vec3 safe=Entity.collideBoundingBox(victim,velocity,box,level,level.getEntityCollisions(victim,box.expandTowards(velocity)));
        BorosNpcAudio.destruction(owner,victim.position(),broken,false);
        return new ThrowStep(safe,broken,List.copyOf(adapter.debris));
    }
    /** Probe alternate loaded corridors without destroying anything or requesting chunks. */
    public static Vec3 detour(BorosEntity owner,Vec3 requested,Vec3 fallback) {
        double speed=Math.min(1.6,Math.max(.5,requested.length()));
        Vec3 forward=new Vec3(requested.x,0,requested.z).normalize();
        Vec3 side=new Vec3(-forward.z,0,forward.x);
        Vec3 best=fallback;double score=fallback.lengthSqr();
        for(Vec3 direction:List.of(forward.add(0,1.2,0),side.add(0,.5,0),side.scale(-1).add(0,.5,0),new Vec3(0,1,0))) {
            Vec3 candidate=direction.normalize().scale(speed);boolean clear=true;
            for(int i=1;i<=8;i++) {
                AABB box=owner.getBoundingBox().move(candidate.scale(i/8.0));
                if(!loadedArea(owner,box) || !owner.level().noCollision(owner,box)){clear=false;break;}
            }
            double value=candidate.lengthSqr()+Math.max(0,candidate.dot(forward))*.1;
            if(clear && value>score){best=candidate;score=value;}
        }
        return best;
    }
    public static int impact(BorosEntity owner, Vec3 center, double radius) {
        return impact(owner,center,radius,false);
    }
    public static int impact(BorosEntity owner, Vec3 center, double radius,boolean preserveFooting) {
        ServerLevel level=(ServerLevel)owner.level();
        if (!ForgeEventFactory.getMobGriefingEvent(level,owner)) return 0;
        Budget old=BUDGETS.get(level);long now=level.getGameTime();
        int used=old!=null && old.tick==now?old.used:0, attempts=0, destroyed=0;
        BorosNpcTerrain adapter=new BorosNpcTerrain(owner);
        if(preserveFooting)adapter.supportY=owner.getY()+.08;
        BlockPos c=BlockPos.containing(center);int r=(int)Math.ceil(radius);
        var offsets=IMPACT_OFFSETS.computeIfAbsent(r,key->{
            var list=new java.util.ArrayList<BlockPos>();
            for(BlockPos offset:BlockPos.betweenClosed(new BlockPos(-key,-key,-key),new BlockPos(key,key,key)))list.add(offset.immutable());
            list.sort(java.util.Comparator.comparingDouble(p->p.distSqr(BlockPos.ZERO)));
            return java.util.List.copyOf(list);
        });
        for(BlockPos offset:offsets) {
            BlockPos pos=c.offset(offset);
            if (attempts>=Math.min(160,Math.max(0,1024-used))) break;
            Vec3 d=Vec3.atCenterOf(pos).subtract(center);
            double edge=radius*(.9+.1*Math.sin(pos.getX()*1.7+pos.getY()*.9+pos.getZ()*1.3));
            if (d.lengthSqr()>edge*edge) continue;
            var cell=new BorosTerrainSweep.Cell(pos.getX(),pos.getY(),pos.getZ());
            if(adapter.kind(cell)==BorosTerrainSweep.Kind.SOLID){attempts++;if(adapter.breakBlock(cell))destroyed++;}
        }
        BUDGETS.put(level,new Budget(now,used+attempts));
        boolean beam=owner.action()==com.onepunchcrafts.runtime.combat.BorosNpcRules.Action.ENERGY_BLAST
                || owner.action()==com.onepunchcrafts.runtime.combat.BorosNpcRules.Action.CHEST_BEAM;
        BorosNpcAudio.destruction(owner,center,destroyed,beam);
        return destroyed;
    }
}
