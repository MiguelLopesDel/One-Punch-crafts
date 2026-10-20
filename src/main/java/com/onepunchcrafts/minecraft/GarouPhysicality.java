package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Bodily strength outside named techniques, with bounded server-owned terrain edits. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts")
public final class GarouPhysicality {
    private static final java.util.UUID STEP = java.util.UUID.fromString("62392472-b8a9-4a6b-bfc2-fbd6853b2dfa");
    private record Budget(long tick, int used) {}
    private static final java.util.Map<ServerPlayer, Budget> BUDGET = new java.util.WeakHashMap<>();
    private record HasteLease(int amplifier,net.minecraft.nbt.CompoundTag previous,long capturedAt) {}
    private static final java.util.Map<ServerPlayer,HasteLease> OWN_HASTE=new java.util.WeakHashMap<>();
    private GarouPhysicality() {}
    private static boolean garou(Player p) {
        return HelpUtility.getSkillData(p).getPowerState().powerSetId().equals(GarouContent.POWER_SET);
    }
    private static boolean available(Player p) {
        return garou(p) && p.isAlive() && !p.isSpectator() && !p.isPassenger()
                && !HelpUtility.getSkillData(p).getPowerState().tags().contains(GarouContent.TAG_ASCENDING)
                && (!(p instanceof ServerPlayer) || !GodSlayerHold.isHeld(p) && !GravityWells.crushed(p));
    }
    private static int stage(Player p) {
        var tags=HelpUtility.getSkillData(p).getPowerState().tags();
        if (tags.contains(GarouContent.TAG_COSMIC)) return 5;
        for(int i=4;i>0;i--) if(tags.contains(GarouContent.MONSTER_STAGE_TAGS.get(i-1)))return i;
        return 0;
    }
    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof Player p) || !garou(p)) return;
        if (!available(p)) { p.setDeltaMovement(p.getDeltaMovement().multiply(1,0,1)); return; }
        if(p.isShiftKeyDown() || p.isInWaterOrBubble() || p.isInLava())return;
        double impulse=0.9+stage(p)*0.13+(p.isSprinting()?0.25:0);
        if(p instanceof ServerPlayer server)breach(server,new Vec3(0,impulse+0.1,0));
        p.setDeltaMovement(p.getDeltaMovement().x,Math.max(p.getDeltaMovement().y,impulse),p.getDeltaMovement().z);
    }
    @SubscribeEvent public static void landing(LivingFallEvent event) {
        if(event.getEntity() instanceof Player p && garou(p))
            event.setDistance(Math.max(0,event.getDistance()-(18+stage(p)*10)));
    }
    public static int airJumpLimit(Player p) {
        return stage(p)>=3?0:2+stage(p);
    }
    public static void airJump(Player p) {
        if(!available(p))return;
        p.setDeltaMovement(p.getDeltaMovement().x,0.9+stage(p)*0.13,p.getDeltaMovement().z);
        p.fallDistance=0;
    }

    private static net.minecraft.world.phys.BlockHitResult aim(ServerPlayer p,double range) {
        Vec3 from=p.getEyePosition();
        return com.onepunchcrafts.common.nuclear.LoadedRay.clip(p.serverLevel(),
                new net.minecraft.world.level.ClipContext(from,from.add(p.getLookAngle().scale(range)),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE,p));
    }
    public static boolean physicalStrike(com.onepunchcrafts.api.Id id) {
        return java.util.Set.of(GarouContent.JAB_STRIKE,GarouContent.HEAVY_STRIKE,GarouContent.FLOW_STRIKE,
                GarouContent.MARTIAL_STRIKE,GarouContent.CROSS_STRIKE,GarouContent.WHIRLWIND_STRIKE,
                GarouContent.SIDE_KICK_STRIKE,GarouContent.UPPERCUT_STRIKE,GarouContent.CROSS_FANG_STRIKE,
                GarouContent.CROSS_FANG_FLOW_STRIKE,GarouContent.CROSS_FANG_CUT_STRIKE,
                GarouContent.GOD_SLAYER_STRIKE,GarouContent.GOD_SLAYER_STORM_STRIKE,
                GarouContent.MONSTER_ARM_STRIKE).contains(id);
    }
    public static void attackTerrain(ServerPlayer p,double range,boolean heavy) {
        if(!available(p))return;
        var hit=aim(p,Math.min(6,range));
        if(hit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK)impact(p,hit.getLocation(),heavy);
    }
    public static void impact(ServerPlayer p,Vec3 center,boolean heavy) {
        if(!available(p) || p.getEyePosition().distanceToSqr(center)>64)return;
        double radius=(heavy?1.65:0.65)+stage(p)*0.14;
        Vec3 axis=p.getLookAngle();
        Vec3 origin=center.add(axis.scale(heavy?0.3:0.1));
        long seed=p.getUUID().getLeastSignificantBits() ^ p.serverLevel().getGameTime()*341873128712L;
        breakArea(p,new AABB(origin,origin).inflate(radius*1.6),position->{
            Vec3 delta=Vec3.atCenterOf(position).subtract(origin);
            return com.onepunchcrafts.runtime.combat.GarouImpactShape.contains(delta.x,delta.y,delta.z,
                    axis.x,axis.y,axis.z,radius,seed);
        });
    }
    /** A basic heavy strike is independent of the selected supernatural technique. */
    public static void heavyPunch(ServerPlayer p) {
        if(!available(p))return;
        attackTerrain(p,4.5,true);
        Vec3 from=p.getEyePosition(),end=aim(p,4.5).getLocation();
        net.minecraft.world.entity.LivingEntity closest=null;
        double distance=from.distanceToSqr(end);
        for(var target:p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new AABB(from,end).inflate(1),e->e!=p && e.isAlive() && !e.isSpectator() && !p.isAlliedTo(e))) {
            if(target instanceof ServerPlayer other && !p.canHarmPlayer(other))continue;
            var contact=target.getBoundingBox().inflate(0.3).clip(from,end);
            if(contact.isPresent() && contact.get().distanceToSqr(from)<distance) {
                distance=contact.get().distanceToSqr(from);closest=target;
            }
        }
        if(closest!=null)new MinecraftExecutionSink(p).strike(GarouContent.HEAVY_STRIKE,closest.getStringUUID());
        com.onepunchcrafts.network.packet.GarouVfxPacket.broadcast(p.serverLevel(),
                new com.onepunchcrafts.network.packet.GarouVfxPacket(p.getId(),from.add(p.getLookAngle().scale(1.5)),
                        p.getLookAngle(),0.8f,com.onepunchcrafts.network.packet.GarouVfxPacket.CROSS_IMPACT,8));
        p.serverLevel().playSound(null,p.blockPosition(),net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_STRONG,
                net.minecraft.sounds.SoundSource.PLAYERS,0.8f,0.85f);
        GarouCombatSystem.afterAttack(p);
    }
    public static void tick(ServerPlayer p) {
        if(p.isAlive() && !p.isSpectator() && p.tickCount%20==0) {
            int amplifier=4+stage(p)*2;
            var haste=p.getEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
            if(haste==null || haste.getAmplifier()<amplifier
                    || haste.getAmplifier()==amplifier && haste.getDuration()<80) {
                HasteLease own=OWN_HASTE.get(p);
                boolean refreshing=own!=null && haste!=null && haste.getAmplifier()==own.amplifier()
                        && haste.getDuration()<=220 && !haste.isVisible();
                net.minecraft.nbt.CompoundTag previous=refreshing?own.previous():
                        haste==null?null:haste.save(new net.minecraft.nbt.CompoundTag());
                long capturedAt=refreshing?own.capturedAt():p.serverLevel().getGameTime();
                p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.DIG_SPEED,220,amplifier,false,false,true));
                OWN_HASTE.put(p,new HasteLease(amplifier,previous,capturedAt));
            }
        }
        var step=p.getAttribute(net.minecraftforge.common.ForgeMod.STEP_HEIGHT_ADDITION.get());
        if(step!=null) {
            double height=0.5+stage(p)*0.1;
            var modifier=step.getModifier(STEP);
            if(modifier==null || modifier.getAmount()!=height) {
                step.removeModifier(STEP);
                step.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        STEP,"Garou physical step",height,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION));
            }
        }
        if(!available(p) || !p.isSprinting() || p.isShiftKeyDown() || !p.horizontalCollision
                || p.isInWaterOrBubble() || p.isInLava())return;
        if((GarouCombatSystem.heldFlags(p)&com.onepunchcrafts.network.packet.GarouCombatInputPacket.FORWARD)==0)return;
        Vec3 direction=p.getLookAngle().multiply(1,0,1);
        if(direction.lengthSqr()>0.01)breach(p,direction.normalize().scale(1.2));
    }
    public static void clear(ServerPlayer p) {
        BUDGET.remove(p);
        HasteLease own=OWN_HASTE.remove(p);
        var haste=p.getEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
        if(own!=null && haste!=null && haste.getAmplifier()==own.amplifier() && haste.getDuration()<=220 && !haste.isVisible()) {
            p.removeEffect(net.minecraft.world.effect.MobEffects.DIG_SPEED);
            if(own.previous()!=null) {
                var remaining=ageEffect(own.previous(),Math.max(0,p.serverLevel().getGameTime()-own.capturedAt()));
                var restored=remaining.isEmpty()?null:net.minecraft.world.effect.MobEffectInstance.load(remaining);
                if(restored!=null)p.addEffect(restored);
            }
        }
        var step=p.getAttribute(net.minecraftforge.common.ForgeMod.STEP_HEIGHT_ADDITION.get());
        if(step!=null)step.removeModifier(STEP);
    }
    /** Restore external potion layers with their elapsed durations, without renewing them. */
    private static net.minecraft.nbt.CompoundTag ageEffect(net.minecraft.nbt.CompoundTag saved,long elapsed) {
        var result=saved.copy();
        if(result.contains("HiddenEffect",10)) {
            var hidden=ageEffect(result.getCompound("HiddenEffect"),elapsed);
            if(hidden.isEmpty())result.remove("HiddenEffect");else result.put("HiddenEffect",hidden);
        }
        int duration=result.getInt("Duration");
        if(duration>=0) {
            int remaining=(int)Math.max(0,duration-Math.min(duration,elapsed));
            result.putInt("Duration",remaining);
            if(remaining==0)return result.contains("HiddenEffect",10)?result.getCompound("HiddenEffect"):new net.minecraft.nbt.CompoundTag();
        }
        return result;
    }

    /** Only the swept body corridor is cleared; unloaded chunks remain untouched. */
    public static void breach(ServerPlayer p,Vec3 motion) {
        if(!available(p) || p.isShiftKeyDown() || motion.lengthSqr()<0.001)return;
        double length=motion.length();
        if (!Double.isFinite(length) || length>128)return;
        double distance=Math.min(4,length);
        int steps=Math.max(1,(int)Math.ceil(distance/0.35));
        for(int i=1;i<=steps;i++) {
            Vec3 next=motion.normalize().scale(distance*i/steps);
            breakArea(p,p.getBoundingBox().deflate(0.01).move(next));
            // An indestructible/protected wall stops both the character and further destruction.
            if(GarouFlightCollision.clip(p,next,false).subtract(next).lengthSqr()>0.0001)break;
        }
    }
    private static int breakArea(ServerPlayer p,AABB area) {
        return breakArea(p,area,position->true);
    }
    private static int breakArea(ServerPlayer p,AABB area,java.util.function.Predicate<BlockPos> includes) {
        if(!p.mayBuild() || area.getXsize()>12 || area.getYsize()>12 || area.getZsize()>12)return 0;
        var level=p.serverLevel();long now=level.getGameTime();Budget budget=BUDGET.get(p);
        int used=budget!=null && budget.tick==now?budget.used:0;
        int limit=24+stage(p)*12,broken=0,soundState=0;
        BlockPos sound=null;
        var candidates=new java.util.ArrayList<BlockPos>();
        for(BlockPos position:BlockPos.betweenClosed(BlockPos.containing(area.minX,area.minY,area.minZ),
                BlockPos.containing(area.maxX,area.maxY,area.maxZ)))
            if(includes.test(position))candidates.add(position.immutable());
        // Spend the bounded budget from the impact core out, never as a lexicographic square slice.
        candidates.sort(java.util.Comparator.comparingDouble(position->position.distToCenterSqr(area.getCenter())));
        for(BlockPos cursor:candidates) {
            if(used>=limit)break;
            if(level.isOutsideBuildHeight(cursor) || !level.getWorldBorder().isWithinBounds(cursor))continue;
            var chunk=level.getChunkSource().getChunkNow(cursor.getX()>>4,cursor.getZ()>>4);
            if(chunk==null)continue;
            boolean loaded=true;
            // Shapes and neighbor notifications can read the next chunk at a border.
            for(int cx=(cursor.getX()-1)>>4;cx<=(cursor.getX()+1)>>4 && loaded;cx++)
                for(int cz=(cursor.getZ()-1)>>4;cz<=(cursor.getZ()+1)>>4;cz++)
                    if(level.getChunkSource().getChunkNow(cx,cz)==null){loaded=false;break;}
            if(!loaded)continue;
            var block=chunk.getBlockState(cursor);
            if(block.isAir() || block.hasBlockEntity() || block.getCollisionShape(level,cursor).isEmpty())continue;
            float hardness=block.getDestroySpeed(level,cursor);
            if(hardness<0 || hardness>50+stage(p)*20)continue;
            if(!level.mayInteract(p,cursor) || p.blockActionRestricted(level,cursor,p.gameMode.getGameModeForPlayer()))continue;
            used++;
            int experience=ForgeHooks.onBlockBreakEvent(level,p.gameMode.getGameModeForPlayer(),p,cursor);
            if(experience<0)continue;
            BlockPos position=cursor.immutable();
            var tool=p.getMainHandItem().copy();
            // Removal performs normal neighbor updates; loot uses the real tool, player and gamerules.
            if(level.destroyBlock(position,false,p,32)) {
                if(!p.isCreative()) {
                    Block.dropResources(block,level,position,null,p,tool,false);
                    if(experience>0)block.getBlock().popExperience(level,position,experience);
                }
                broken++;sound=position;soundState=Block.getId(block);
            }
        }
        BUDGET.put(p,new Budget(now,used));
        if(sound!=null)level.levelEvent(2001,sound,soundState);
        return broken;
    }
}
