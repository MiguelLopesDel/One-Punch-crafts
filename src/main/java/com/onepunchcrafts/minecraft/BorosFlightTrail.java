package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.BorosFlightVfxPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.WeakHashMap;

/** Swept, bounded physical destruction and surface heating. Never requests a chunk. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid="onepunchcrafts")
public final class BorosFlightTrail {
    private record Budget(long tick, int core, int wake) {}
    private static final WeakHashMap<ServerPlayer, Budget> BUDGET = new WeakHashMap<>();
    private static final String GRAVITY_LEASE = "onepunchcrafts.boros.flight_gravity";
    private static final String GRAVITY_PREVIOUS = "onepunchcrafts.boros.previous_gravity";
    private record Heat(long tick,java.util.LinkedHashSet<BlockPos> surface,java.util.ArrayList<BlockPos> debris) {}
    private static final WeakHashMap<ServerPlayer,Heat> HEAT=new WeakHashMap<>();
    private static final WeakHashMap<ServerPlayer,Long> WATER_SOUND = new WeakHashMap<>();
    private BorosFlightTrail() {}

    public static boolean active(ServerPlayer p) {
        return p.isAlive() && !p.isSpectator() && !p.isPassenger()
                && com.onepunchcrafts.util.HelpUtility.getSkillData(p).getSkillPack()
                    instanceof com.onepunchcrafts.common.skills.boros.BorosPack boros && boros.isFlightActive();
    }

    @net.minecraftforge.eventbus.api.SubscribeEvent
    public static void gravity(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        if(event.phase!=net.minecraftforge.event.TickEvent.Phase.END || !(event.player instanceof ServerPlayer p))return;
        boolean flying=active(p);
        var data=p.getPersistentData();
        if(flying) {
            if(!data.getBoolean(GRAVITY_LEASE)) {
                data.putBoolean(GRAVITY_PREVIOUS,p.isNoGravity());
                data.putBoolean(GRAVITY_LEASE,true);
            }
            p.setNoGravity(true);
        } else if(data.getBoolean(GRAVITY_LEASE)) {
            p.setNoGravity(data.getBoolean(GRAVITY_PREVIOUS));
            if(p.getDeltaMovement().length()>3) {
                p.setDeltaMovement(p.getDeltaMovement().normalize().scale(3));
                p.hurtMarked=true;
            }
            data.remove(GRAVITY_LEASE);
            data.remove(GRAVITY_PREVIOUS);
            NetworkRegister.sendToTrackingAndSelf(p,new BorosFlightVfxPacket(p.getId(),p.position(),Vec3.ZERO,0,0,false,p.position(),java.util.List.of(),java.util.List.of()));
        }
    }

    private static BlockState loaded(ServerPlayer p, BlockPos pos) {
        var level = p.serverLevel();
        if (level.isOutsideBuildHeight(pos)) return null;
        // Neighbor updates and collision shapes need an already loaded margin.
        for (int x = (pos.getX()-2)>>4; x <= (pos.getX()+2)>>4; x++)
            for (int z = (pos.getZ()-2)>>4; z <= (pos.getZ()+2)>>4; z++)
                if (level.getChunkSource().getChunkNow(x,z) == null) return null;
        return level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4).getBlockState(pos);
    }

    private static boolean editable(ServerPlayer p, BlockPos pos, BlockState state) {
        return state != null && p.mayBuild() && !p.isSpectator() && !state.isAir()
                && !state.hasBlockEntity() && state.getDestroySpeed(p.level(),pos) >= 0
                && state.getDestroySpeed(p.level(),pos) <= 100
                && p.level().getWorldBorder().isWithinBounds(pos)
                && p.level().mayInteract(p,pos)
                && !p.blockActionRestricted(p.level(),pos,p.gameMode.getGameModeForPlayer());
    }

    /** Physical propulsion is not a mining click: held swords must not pre-cancel the power. */
    private static int permitBreak(ServerPlayer p,BlockPos pos,BlockState state) {
        var event=new net.minecraftforge.event.level.BlockEvent.BreakEvent(p.serverLevel(),pos,state,p);
        if(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(event))return -1;
        return event.getExpToDrop();
    }

    public static com.onepunchcrafts.runtime.combat.BorosTerrainSweep.Result clearPath(ServerPlayer p, Vec3 motion, int form) {
        var level=p.serverLevel();
        long now=level.getGameTime();
        Budget old=BUDGET.get(p);
        int core=old!=null && old.tick==now?old.core:0,wake=old!=null && old.tick==now?old.wake:0;
        var adapter=new LoadedTerrainDestruction(p,Double.NEGATIVE_INFINITY);
        var box=p.getBoundingBox();
        var result=com.onepunchcrafts.runtime.combat.BorosTerrainSweep.clear(adapter,
                new com.onepunchcrafts.runtime.combat.BorosTerrainSweep.Box(box.minX,box.minY,box.minZ,box.maxX,box.maxY,box.maxZ),
                motion.x,motion.y,motion.z,form,
                Math.max(0,com.onepunchcrafts.runtime.combat.BorosTerrainSweep.coreBudget(form)-core),
                Math.max(0,com.onepunchcrafts.runtime.combat.BorosTerrainSweep.wakeBudget(form)-wake),now);
        BUDGET.put(p,new Budget(now,core+result.coreAttempts(),wake+result.wakeAttempts()));
        Heat heat=HEAT.get(p);
        if(heat==null || heat.tick!=now) {
            heat=new Heat(now,new java.util.LinkedHashSet<>(),new java.util.ArrayList<>());HEAT.put(p,heat);
        }
        var removed=adapter.removed();
        for(int i=0;i<removed.size();i++) {
            BlockPos pos=removed.get(i);
            if(heat.debris.size()<12 && i%Math.max(1,removed.size()/12)==0)heat.debris.add(pos);
            if(heat.surface.size()>=256)continue;
            for(var direction:net.minecraft.core.Direction.values()) {
                BlockPos neighbor=pos.relative(direction);var state=loaded(p,neighbor);
                if(state!=null && !state.isAir() && !state.getCollisionShape(level,neighbor).isEmpty())
                    heat.surface.add(neighbor.immutable());
            }
        }
        adapter.flush();
        return result;
    }

    /** Sample the actual move, including water crossed between its endpoints. */
    public static void waterContact(ServerPlayer player, Vec3 motion) {
        double length=motion.length();
        double heat=com.onepunchcrafts.runtime.combat.BorosHeatMath.intensity(length);
        if(heat<.05 || !Double.isFinite(length) || length>64)return;
        long now=player.level().getGameTime();
        Long last=WATER_SOUND.get(player);
        if(last!=null && now>=last && now-last<8)return;
        int steps=Math.max(1,(int)Math.ceil(length/.75));
        for(int step=0;step<=steps;step++) {
            var box=player.getBoundingBox().move(motion.scale(step/(double)steps));
            for(BlockPos pos:BlockPos.betweenClosed(BlockPos.containing(box.minX,box.minY,box.minZ),
                    BlockPos.containing(box.maxX,box.maxY,box.maxZ))) {
                if(player.level().isOutsideBuildHeight(pos))continue;
                var chunk=player.serverLevel().getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
                if(chunk==null)continue;
                var fluid=chunk.getFluidState(pos);
                if(!fluid.is(net.minecraft.tags.FluidTags.WATER)
                        || pos.getY()+fluid.getOwnHeight()<=box.minY || pos.getY()>=box.maxY)continue;
                WATER_SOUND.put(player,now);
                player.level().playSound(null,pos,SoundEvents.FIRE_EXTINGUISH,SoundSource.PLAYERS,
                        (float)(.3+heat*.95),(float)(1.05+(1-heat)*.4+player.getRandom().nextDouble()*.15));
                player.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                        pos.getX()+.5,pos.getY()+.8,pos.getZ()+.5,(int)Math.ceil(3+heat*10),.4,.25,.4,.025);
                return;
            }
        }
    }

    public static void tick(ServerPlayer p, Vec3 velocity, int form, boolean destructive) {
        double speed=velocity.length();
        double heat=com.onepunchcrafts.runtime.combat.BorosHeatMath.intensity(speed);
        var hot=new ArrayList<BlockPos>();
        var debris=new ArrayList<BlockPos>();
        Heat impact=HEAT.remove(p);
        if(impact!=null && impact.tick==p.level().getGameTime()) {
            int surfaceLimit=(int)Math.ceil(256*heat);
            for(BlockPos pos:impact.surface) { if(hot.size()>=surfaceLimit)break;hot.add(pos); }
            int debrisLimit=(int)Math.ceil(12*heat);
            for(BlockPos pos:impact.debris) { if(debris.size()>=debrisLimit)break;debris.add(pos); }
        }
        int surfaceCount=hot.size();
        int edits=0;
        int surfaceLimit=(int)Math.ceil(32*heat);
        int meltLimit=(int)Math.ceil(16*heat*heat);
        if(destructive && form>0 && speed>1.6 && p.tickCount%2==0) {
            // Sample a wide, irregular trail behind the flyer; only exposed nearby ground melts.
            var seen=new java.util.HashSet<BlockPos>();
            for(int sample=0;sample<50 && hot.size()-surfaceCount<surfaceLimit;sample++) {
                int i=sample%25,dx=i%5-2,dz=i/5-2;
                if(dx*dx+dz*dz>1+heat*4+(p.tickCount+i)%3)continue;
                Vec3 center=p.position().subtract(velocity.scale(sample<25?0.2:1.1));
                BlockPos start=BlockPos.containing(center).offset(dx,0,dz);
                for(int down=0;down<=5;down++) {
                    BlockPos pos=start.below(down);
                    BlockState state=loaded(p,pos),above=loaded(p,pos.above());
                    if(state==null || above==null)break;
                    if(state.isAir())continue;
                    if(!editable(p,pos,state) || !above.isAir() || !state.isSolidRender(p.level(),pos))break;
                    if(!seen.add(pos))break;
                    hot.add(pos);
                    boolean meltable=state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.DIRT)
                            || state.is(BlockTags.SAND) || state.is(Blocks.COBBLESTONE);
                    if(meltable && heat>.4 && edits<meltLimit && permitBreak(p,pos,state)>=0) {
                        boolean lava=heat>.78 && (i+p.tickCount/2)%7==0;
                        p.level().setBlock(pos,lava?Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL,4)
                                :Blocks.MAGMA_BLOCK.defaultBlockState(),3);
                        if(lava)p.level().scheduleTick(pos,net.minecraft.world.level.material.Fluids.LAVA,30);
                        edits++;
                    }
                    if(heat>.25 && hot.size()%5==0) {
                        p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.LAVA,
                                pos.getX()+0.5,pos.getY()+1.1,pos.getZ()+0.5,2,0.3,0.15,0.3,0.02);
                        p.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE,
                                pos.getX()+0.5,pos.getY()+1.1,pos.getZ()+0.5,1,0.2,0.1,0.2,0.04);
                    }
                    break;
                }
            }
        }
        var packet=new BorosFlightVfxPacket(p.getId(),p.position().add(0,0.9,0),velocity,(float)speed,form,true,p.position(),hot,debris);
        // Full precision authoritative status reaches the owner every tick, including hover.
        NetworkRegister.sendToPlayer(p,packet);
        if(p.tickCount%2==0)for(ServerPlayer viewer:p.serverLevel().players())
            if(viewer!=p && viewer.distanceToSqr(p)<160*160)NetworkRegister.sendToPlayer(viewer,packet);
        if(speed>4 && p.tickCount%16==0)
            p.level().playSound(null,p.blockPosition(),SoundEvents.FIREWORK_ROCKET_BLAST,
                    SoundSource.PLAYERS,1.3f,0.5f);
    }
}
