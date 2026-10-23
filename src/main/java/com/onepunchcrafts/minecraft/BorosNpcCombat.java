package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.combat.DamageContext;
import com.onepunchcrafts.api.combat.DamageSpec;
import com.onepunchcrafts.api.combat.DamageTier;
import com.onepunchcrafts.common.entity.BorosEntity;
import com.onepunchcrafts.common.nuclear.LoadedRay;
import com.onepunchcrafts.common.nuclear.NuclearCarver;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.BorosBeamVfxPacket;
import com.onepunchcrafts.runtime.OnePunchRuntime;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.ForgeEventFactory;
import java.util.Set;

/** NPC attacks use the same damage pipeline and existing beam shaders as the player. */
public final class BorosNpcCombat {
    private static final Id PROJECTILE = Id.parse("onepunchcrafts:damage/projectile");
    private BorosNpcCombat() {}
    public static boolean opponent(BorosEntity caster, LivingEntity target) {
        return target != caster && target.isAlive() && !target.isSpectator() && !caster.isAlliedTo(target)
                && !(target instanceof BorosEntity) && !(target instanceof com.onepunchcrafts.compat.encounter.EncounterDecoy)
                && (!(target instanceof Player player) || !player.isCreative());
    }
    public static boolean huntTarget(BorosEntity caster,LivingEntity candidate) {
        return opponent(caster,candidate) && (candidate instanceof Player
                || candidate instanceof net.minecraft.world.entity.monster.Enemy
                || candidate.getType().getCategory()==net.minecraft.world.entity.MobCategory.MONSTER);
    }
    /** How strong a creature looks to Boros when he picks his opponent (BorosRivalry). */
    public static double power(LivingEntity target) {
        var attack = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
        boolean saitama = target instanceof net.minecraft.server.level.ServerPlayer player
                && com.onepunchcrafts.util.HelpUtility.isSaitamaServerSide(player);
        return com.onepunchcrafts.runtime.combat.BorosRivalry.power(target.getMaxHealth(), target.getArmorValue(),
                attack == null ? 0 : attack.getValue(), saitama);
    }
    /** A creature this tough is a real fight for Boros, whatever it is. */
    public static final double STRONG_HEALTH = 1_000_000;

    /**
     * A strong opponent: someone with one of the mod's powers (Saitama, Garou, a Boros), or anything
     * built like a boss. Ordinary mobs and powerless players are not.
     */
    public static boolean strong(LivingEntity target) {
        // A boss he has a playbook for is a real fight, whatever its health says.
        if (com.onepunchcrafts.compat.encounter.EncounterPlaybooks.find(target) != null) return true;
        if (target instanceof net.minecraft.server.level.ServerPlayer player) {
            var data = com.onepunchcrafts.util.HelpUtility.getSkillData(player);
            return !data.getPowerState().powerSetId().equals(com.onepunchcrafts.runtime.state.PowerState.NONE)
                    || com.onepunchcrafts.util.HelpUtility.isSaitamaServerSide(player)
                    || data.getSkillPack() instanceof com.onepunchcrafts.common.skills.boros.BorosPack;
        }
        return target.getMaxHealth() >= STRONG_HEALTH;
    }

    /** How seriously Boros fights this opponent (BorosOpponentTier). */
    public static com.onepunchcrafts.runtime.combat.BorosOpponentTier tier(LivingEntity target) {
        int garouStage = -1;
        boolean rivalByNature = com.onepunchcrafts.compat.encounter.EncounterPlaybooks.find(target) != null, cosmic = false;
        if (target instanceof net.minecraft.server.level.ServerPlayer player) {
            var data = com.onepunchcrafts.util.HelpUtility.getSkillData(player);
            rivalByNature |= com.onepunchcrafts.util.HelpUtility.isSaitamaServerSide(player)
                    || data.getSkillPack() instanceof com.onepunchcrafts.common.skills.boros.BorosPack;
            if (data.getPowerState().powerSetId().equals(com.onepunchcrafts.content.GarouContent.POWER_SET)) {
                garouStage = com.onepunchcrafts.minecraft.GarouMonsterization.stage(player);
                var tags = data.getPowerState().tags();
                cosmic = tags.contains(com.onepunchcrafts.content.GarouContent.TAG_COSMIC)
                        || tags.contains(com.onepunchcrafts.content.GarouContent.TAG_ASCENDING);
            }
        }
        return com.onepunchcrafts.runtime.combat.BorosOpponentTier.of(rivalByNature, garouStage, cosmic, target.getMaxHealth());
    }

    public static boolean visible(BorosEntity caster, LivingEntity target) {
        if (!BorosNpcTerrain.loadedArea(caster,new AABB(caster.getEyePosition(),target.getEyePosition()))) return false;
        return !LoadedRay.blocked((ServerLevel)caster.level(),new ClipContext(caster.getEyePosition(),target.getEyePosition(),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,caster));
    }
    /** React to an observed incoming trajectory, not the shooter's future aim or inputs. */
    public static boolean incomingProjectile(BorosEntity caster) {
        int inspected=0;
        Vec3 center=caster.getBoundingBox().getCenter();
        for(var projectile:caster.level().getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,
                caster.getBoundingBox().inflate(10),p->p.getOwner()!=caster && !p.onGround())) {
            if(++inspected>32)break;
            Vec3 motion=projectile.getDeltaMovement(),to=center.subtract(projectile.position());
            if(motion.lengthSqr()<.04)continue;
            double ticks=to.dot(motion)/motion.lengthSqr();
            if(ticks>0 && ticks<8 && to.subtract(motion.scale(ticks)).lengthSqr()<2.25
                    && BorosNpcTerrain.loadedArea(caster,new AABB(projectile.position(),center))
                    && !LoadedRay.blocked((ServerLevel)caster.level(),new ClipContext(projectile.position(),center,
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,caster)))return true;
        }
        return false;
    }
    public static boolean hit(BorosEntity caster, LivingEntity target, String move, double multiplier, boolean ranged) {
        return hitExact(caster,target,move,caster.getAttributeValue(Attributes.ATTACK_DAMAGE)*multiplier,ranged);
    }
    public static boolean hitExact(BorosEntity caster,LivingEntity target,String move,double amount,boolean ranged) {
        if(!opponent(caster,target))return false;
        // A boss whose rules only accept players and explosions: his blow detonates (EncounterPlaybooks).
        if(com.onepunchcrafts.compat.encounter.EncounterPlaybooks.explosiveBlows(target))
            return com.onepunchcrafts.compat.encounter.EncounterPlaybooks.explode(caster,target,(float)amount);
        DamageSpec spec = new DamageSpec(Id.parse("onepunchcrafts:strike/boros_npc_"+move),
                ranged ? DamageTier.DRAGON : DamageTier.ENHANCED,
                amount,false,DamageSpec.IFramePolicy.IGNORE,
                ranged ? Set.of(PROJECTILE) : Set.of());
        MinecraftDamageAdapter adapter = new MinecraftDamageAdapter(caster,target);
        var result = OnePunchRuntime.DAMAGE.execute(new DamageContext(caster.getStringUUID(),adapter,spec),adapter);
        caster.dealt(result.healthLost());
        return result.hadEffect();
    }
    public static void strikeVfx(BorosEntity caster,LivingEntity target,int style) {
        Vec3 surface=target.getBoundingBox().getCenter().lerp(target.getEyePosition(),.65);
        Vec3 direction=surface.subtract(caster.getEyePosition()).normalize();
        if(direction.lengthSqr()<.001)direction=caster.getLookAngle();
        Vec3 point=surface.subtract(direction.scale(target.getBbWidth()*.45));
        NetworkRegister.sendToNearby((ServerLevel)caster.level(),point,128,
                new com.onepunchcrafts.network.packet.BorosStrikeVfxPacket(point,direction,style,target.getId()));
        // Environmental response uses cached blocks only and has no independent damage radius.
        var pos=BlockPos.containing(point);var level=(ServerLevel)caster.level();
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk==null)return;
        if(chunk.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER))
            level.sendParticles(ParticleTypes.SPLASH,point.x,point.y,point.z,style==0?4:10,.4,.2,.4,.12);
        else for(int depth=0;depth<4;depth++) {
            var ground=pos.below(depth);var state=chunk.getBlockState(ground);
            if(!state.isAir() && state.getFluidState().isEmpty()) {
                level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK,state),
                        point.x,ground.getY()+1.05,point.z,style==0?4:10,.6,.12,.6,.15);break;
            }
        }
    }
    public static void melee(BorosEntity caster, Action action, int age) {
        ServerLevel level=(ServerLevel)caster.level();
        boolean knee=action==Action.AERIAL_KNEE;
        boolean finalKick=knee || action==Action.KICK || action==Action.RUSH && age==18;
        BorosNpcAudio.swing(caster,finalKick);
        double reach=com.onepunchcrafts.runtime.combat.BorosNpcImpact.reach(action,age);
        boolean connected=false,sounded=false;
        for (LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,caster.getBoundingBox().inflate(reach),
                target->opponent(caster,target))) {
            Vec3 to=target.getBoundingBox().getCenter().subtract(caster.getEyePosition());
            if(to.lengthSqr()>Math.pow(reach+target.getBbWidth()*.5,2) || to.normalize().dot(caster.getLookAngle())<com.onepunchcrafts.runtime.combat.BorosNpcImpact.contactCone(action,age)
                    || !visible(caster,target)) continue;
            // Physical contact is visible even when immunity rejects the damage transaction.
            strikeVfx(caster,target,com.onepunchcrafts.runtime.combat.BorosStrikeMesh.style(action,age,caster.counterStrike()));
            if(!sounded){BorosNpcAudio.punch(caster,target.getBoundingBox().getCenter(),finalKick || caster.counterStrike());sounded=true;}
            String move=knee?"aerial_knee":finalKick?"kick":action==Action.RUSH?"rush_"+age:action.name().toLowerCase(java.util.Locale.ROOT);
            double scale=knee?com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_KNEE:finalKick?com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_KICK
                    :action==Action.CROSS?com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_CROSS:com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_JAB;
            if(caster.counterStrike())scale*=com.onepunchcrafts.runtime.combat.BorosDamageRules.npcCounter(caster.form());
            if(!hit(caster,target,move,scale,false)) continue;
            if(target==caster.getTarget())connected=true;
            double resistance=Math.max(0,1-target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            Vec3 forward=target.position().subtract(caster.position()).multiply(1,0,1).normalize();
            var impulse=com.onepunchcrafts.runtime.combat.BorosNpcImpact.impulse(action,age,caster.form(),
                    new com.onepunchcrafts.runtime.combat.BorosNpcBrain.V(forward.x,0,forward.z),resistance);
            if(impulse.length()>0)target.setDeltaMovement(target.getDeltaMovement().add(impulse.x(),impulse.y(),impulse.z()));
            target.hurtMarked=true;
            level.sendParticles(ParticleTypes.CRIT,target.getX(),target.getY()+target.getBbHeight()*.55,target.getZ(),
                    finalKick?12:5,.18,.22,.18,.08);
        }
        if(knee) {
            Vec3 wake=caster.position().add(0,caster.getBbHeight()*.6,0);
            level.sendParticles(ParticleTypes.CLOUD,wake.x,wake.y,wake.z,8,.3,.8,.3,.12);
        }
        caster.recordExchange(connected);
        Vec3 contact=caster.position().add(0,caster.getBbHeight()*.5,0).add(caster.getLookAngle().scale(1.5));
        if(BorosNpcTerrain.impact(caster,contact,finalKick?(caster.form()==2?3.2:1.8):1.0,true)>0)
            NetworkRegister.sendToNearby(level,contact,128,new com.onepunchcrafts.network.packet.BorosStrikeVfxPacket(
                    contact,caster.getLookAngle(),finalKick?2:0,-2));
    }
    public static void beam(BorosEntity caster, boolean cannon,boolean firstPulse) {
        ServerLevel level=(ServerLevel)caster.level();
        Vec3 direction=caster.lockedAim();
        Vec3 start=caster.position().add(0,caster.getBbHeight()*.60,0).add(direction.scale(.4));
        double range=cannon?(caster.form()==2?112.5:78.75):Math.min(100,40*(caster.form()==2?4:2));
        if(cannon && !firstPulse)range=Math.min(range,caster.lockedBeamRange());
        var terrainHit=LoadedRay.clip(level,new ClipContext(start,start.add(direction.scale(range)),ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,caster));
        Vec3 impact=terrainHit.getLocation();
        if(cannon && firstPulse && terrainHit.getType()==net.minecraft.world.phys.HitResult.Type.BLOCK)
            BorosNpcAudio.destruction(caster,impact,24,true);
        double length=Math.max(.01,start.distanceTo(impact));
        if(cannon && firstPulse)caster.lockBeamRange(length);
        double radius=cannon?(caster.form()==2?3.2:1.8):.8;
        int style=!cannon?BorosBeamVfxPacket.STYLE_ENERGY_PROJECTION:caster.form()==2
                ?BorosBeamVfxPacket.STYLE_ROARING_CANNON_METEORIC:BorosBeamVfxPacket.STYLE_ROARING_CANNON;
        if(firstPulse)NetworkRegister.sendToNearby(level,caster.position(),256,new BorosBeamVfxPacket(caster.getId(),start,direction,length,style,cannon?10:6));
        boolean connected=false;
        for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,new AABB(start,impact).inflate(radius+2),t->opponent(caster,t))) {
            Vec3 center=target.getBoundingBox().getCenter();double along=center.subtract(start).dot(direction);
            double width=radius+target.getBbWidth()*.5;
            if(along<0 || along>length+width || center.distanceToSqr(start.add(direction.scale(Math.min(length,along))))>width*width)continue;
            // Four timed cannon contacts preserve the previous total damage budget.
            if(!hit(caster,target,cannon?"charged_chest_beam":"energy_projection",com.onepunchcrafts.runtime.combat.BorosNpcRules.shotMultiplier(cannon?Action.CHEST_BEAM:Action.ENERGY_BLAST,caster.form()),true))continue;
            if(target==caster.getTarget())connected=true;
            if(!cannon || caster.actionAge(0)>=Action.CHEST_BEAM.contact+9) {
                double resistance=1-target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE);
                var push=com.onepunchcrafts.runtime.combat.BorosNpcImpact.rangedImpulse(cannon,caster.form(),
                        new com.onepunchcrafts.runtime.combat.BorosNpcBrain.V(direction.x,direction.y,direction.z),resistance);
                target.push(push.x(),push.y(),push.z());target.hurtMarked=true;
            }
        }
        caster.recordExchange(connected);
        if(!firstPulse)return;
        level.playSound(null,caster.blockPosition(),SoundEvents.WARDEN_SONIC_BOOM,SoundSource.HOSTILE,cannon?1.5f:1,cannon?.65f:1.25f);
        level.sendParticles(ParticleTypes.EXPLOSION,impact.x,impact.y,impact.z,cannon?6:2,.5,.5,.5,.03);
        if(ForgeEventFactory.getMobGriefingEvent(level,caster)) {
            if(cannon) NuclearCarver.startImpact(level,BlockPos.containing(impact),caster.form()==2?14:8);
            else BorosNpcTerrain.impact(caster,impact,caster.form()==2?3.8:2.2);
        }
        if(!cannon && caster.form()==2)meteoricExplosion(caster,impact);
    }
    /** Bounded blast damage and the shared terrain budget avoid vanilla chunk-loading explosions. */
    private static void meteoricExplosion(BorosEntity caster,Vec3 impact) {
        ServerLevel level=(ServerLevel)caster.level();double radius=com.onepunchcrafts.runtime.combat.BorosNpcRules.blastRadius(caster.form());
        level.playSound(null,BlockPos.containing(impact),SoundEvents.GENERIC_EXPLODE,SoundSource.HOSTILE,1.6f,.85f);
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER,impact.x,impact.y,impact.z,1,0,0,0,0);
        for(LivingEntity target:level.getEntitiesOfClass(LivingEntity.class,new AABB(impact,impact).inflate(radius),t->opponent(caster,t))) {
            Vec3 offset=target.getBoundingBox().getCenter().subtract(impact);double distance=offset.length();
            if(distance>=radius || !BorosNpcTerrain.loadedArea(caster,new AABB(impact,target.getEyePosition())))continue;
            Vec3 from=impact.add(offset.normalize().scale(.25));
            if(LoadedRay.blocked(level,new ClipContext(from,target.getEyePosition(),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,caster)))continue;
            double strength=1-distance/radius;
            if(!hit(caster,target,"meteoric_blast",com.onepunchcrafts.runtime.combat.BorosNpcRules.blastMultiplier(caster.form(),distance),true))continue;
            if(target==caster.getTarget())caster.recordExchange(true);
            double resistance=Math.max(0,1-target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            Vec3 push=offset.normalize().scale(2*strength*resistance);
            target.push(push.x,.4*strength*resistance,push.z);target.hurtMarked=true;
        }
    }
}
