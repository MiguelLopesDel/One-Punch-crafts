package com.onepunchcrafts.common.entity;

import com.onepunchcrafts.common.skills.boros.BorosCollapsingStarCannon;
import com.onepunchcrafts.common.skills.boros.BorosConfig;
import com.onepunchcrafts.minecraft.BorosNpcCombat;
import com.onepunchcrafts.minecraft.BorosNpcTerrain;
import com.onepunchcrafts.minecraft.GodSlayerHold;
import com.onepunchcrafts.minecraft.GravityWells;
import com.onepunchcrafts.minecraft.MinecraftDamageAdapter;
import com.onepunchcrafts.runtime.combat.BorosMitigationInterceptor;
import com.onepunchcrafts.runtime.combat.BorosNpcRules;
import com.onepunchcrafts.runtime.combat.BorosNpcBrain;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Persistent, server-owned Boros encounter; no fake player or external character dependency. */
public final class BorosEntity extends Monster {
    private static final EntityDataAccessor<Integer> FORM=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> ACTION=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> ACTION_AT=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Boolean> FLYING=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> ENERGY=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> IMPACT_TARGET=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.INT);
    private final BorosConfig energyRules=new BorosConfig();
    private final ServerBossEvent boss=new ServerBossEvent(Component.translatable("entity.onepunchcrafts.boros"),
            BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.PROGRESS);
    private BorosNpcBrain brain;
    private int lastCarryBeat=-1,lastDriveFrame=-1000;
    private LivingEntity carried;
    private Vec3 driveDirection=Vec3.ZERO;
    private Vec3 driveCenter=Vec3.ZERO;
    private com.onepunchcrafts.runtime.combat.BorosGrabMotion driveMotion;
    private final java.util.Map<Long,int[]> driveHeights=new java.util.HashMap<>();
    private com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.Route driveRoute=com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.Route.MIXED;
    private static final net.minecraft.server.level.TicketType<java.util.UUID> DRIVE_TICKET=
            net.minecraft.server.level.TicketType.create("onepunchcrafts_grab",java.util.Comparator.<java.util.UUID>naturalOrder(),80);
    private final java.util.Set<Long> driveRequested=new java.util.HashSet<>();
    private int driveLoadWait;
    private boolean driveCanWait;
    private final java.util.Set<Long> driveChunks=new java.util.HashSet<>();
    private int driveStalled,lastPunchFrame=-1000,lastCarryFlash=-1000;
    @Override public boolean shouldRiderSit(){return false;}
    private Action pendingContact=Action.IDLE;
    private int pendingContactAge;
    private long pendingContactTick;
    private Action previous=Action.IDLE;
    private int sightAge, unseenTicks;
    private boolean targetVisible;
    private java.util.UUID observedTarget;
    private Vec3 lastSeen=Vec3.ZERO,observedTargetVelocity=Vec3.ZERO,lockedShotTarget=Vec3.ZERO;
    private long lastSeenTick=Long.MIN_VALUE;
    private float armorDamage;
    private int combatTicks,exchanges,idleTicks,decision;
    private boolean ultimateUsed;
    private long lastRegen=Long.MIN_VALUE/2,exhaustedUntil,lastDamage=Long.MIN_VALUE/2;
    private long castEpoch;
    private Vec3 lockedAim=new Vec3(0,0,1),castPosition=Vec3.ZERO;

    public BorosEntity(EntityType<? extends Monster> type,Level level) {
        super(type,level);brain=newBrain();xpReward=250;setPersistenceRequired();setMaxUpStep(1.6f);
    }
    private BorosNpcBrain newBrain(){
        return new BorosNpcBrain(getUUID().getMostSignificantBits()^getUUID().getLeastSignificantBits());
    }
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,BorosNpcRules.HEALTH)
                .add(Attributes.ATTACK_DAMAGE,100_000).add(Attributes.MOVEMENT_SPEED,.32)
                .add(Attributes.FOLLOW_RANGE,256).add(Attributes.KNOCKBACK_RESISTANCE,.55)
                .add(Attributes.ATTACK_KNOCKBACK,1);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();entityData.define(FORM,0);entityData.define(ACTION,Action.IDLE.ordinal());
        entityData.define(ACTION_AT,0L);entityData.define(FLYING,false);entityData.define(ENERGY,BorosNpcRules.ENERGY);entityData.define(IMPACT_TARGET,-1);
    }
    @Override protected void registerGoals() { }
    private final com.onepunchcrafts.runtime.combat.BorosGrappleEscape grappleEscape=new com.onepunchcrafts.runtime.combat.BorosGrappleEscape();
    @Override public boolean canRiderInteract(){return true;}
    public void saitamaEscape(net.minecraft.world.entity.Entity victim) {
        if(!level().isClientSide && holding(victim) && com.onepunchcrafts.util.HelpUtility.isSaitamaServerSide(victim))cancelAction();
    }
    public void interruptHold(net.minecraft.world.entity.Entity victim){if(carried==victim)cancelAction();}
    public boolean holding(net.minecraft.world.entity.Entity victim) {
        return isAlive() && action()==Action.GRAB_DRIVE && (level().isClientSide
                ?impactTarget()==victim.getId() && actionAge(0)<com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.THROW
                :carried==victim && !restrained());
    }
    public int impactTarget(){return entityData.get(IMPACT_TARGET);}
    public int form() { return entityData.get(FORM); }
    public Action action() { return Action.values()[Mth.clamp(entityData.get(ACTION),0,Action.values().length-1)]; }
    public float actionAge(float partial) { return (float)(level().getGameTime()-entityData.get(ACTION_AT))+partial; }
    public boolean flying() { return entityData.get(FLYING); }
    public float energy() { return entityData.get(ENERGY); }
    private double lockedBeamRange;
    public double lockedBeamRange() { return lockedBeamRange; }
    public void lockBeamRange(double range) { lockedBeamRange=range; }
    public Vec3 lockedAim() { return lockedAim; }
    private void energy(float value) { entityData.set(ENERGY,Float.isFinite(value)?Mth.clamp(value,0,BorosNpcRules.ENERGY):0); }
    private boolean restrained() { return isNoAi() || GodSlayerHold.isHeld(this) || GravityWells.crushed(this); }

    @Override public void tick() {
        super.tick();
        if(!level().isClientSide && carried==null && isVehicle())ejectPassengers();
        if(!level().isClientSide && carried!=null && com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.release(isAlive(),restrained(),action()==Action.GRAB_DRIVE,
                carried.isAlive(),carried.getVehicle()==this,carried.level()==level()))releaseCarry(false);
        if(level().isClientSide || !isAlive()) return;
        if(action()==Action.GRAB_DRIVE && com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.orphaned(
                (int)actionAge(0),carried!=null && carried.getVehicle()==this,pendingContact==Action.GRAB_DRIVE))cancelAction();
        long now=level().getGameTime();
        if(restrained()) {
            if(action()!=Action.IDLE) cancelAction();
            entityData.set(FLYING,false);setNoGravity(false);
        }
        if(action()==Action.CSRC && distanceToSqr(castPosition)>16)cancelAction();
        boss.setProgress(Mth.clamp(getHealth()/getMaxHealth(),0,1));
        if(!restrained()) {
            if(now>=exhaustedUntil && action()!=Action.CSRC) {
                if(form()==2) {
                    energy(energy()-BorosConfig.METEORIC_BURST_TICK_COST);
                    if(energy()<=0){setForm(1);cancelAction();}
                } else energy(energy()+energyRules.getRegenerationRate(energy()));
                if(form()>0 && flying())energy(energy()-BorosConfig.FLIGHT_COST);
                if(getHealth()<getMaxHealth())heal(getMaxHealth()/(form()==2?1200:form()==1?4800:12000));
            }
        }
    }
    @Override protected void customServerAiStep() {
        if(restrained())return;
        LivingEntity target=getTarget();
        if(target!=null && (!BorosNpcCombat.opponent(this,target) || target.level()!=level() || distanceToSqr(target)>256*256)) {
            setTarget(null);target=null;
        }
        if(target==null && tickCount%10==0) {
            target=((ServerLevel)level()).getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(48),p->BorosNpcCombat.huntTarget(this,p))
                    .stream().sorted(java.util.Comparator.comparingDouble(this::distanceToSqr)).limit(24)
                    .filter(p->BorosNpcCombat.visible(this,p)).findFirst().orElse(null);
            setTarget(target);
        }
        if(target==null) {
            if(++idleTicks>200){combatTicks=0;exchanges=0;ultimateUsed=false;}
            if(action()!=Action.IDLE)cancelAction();
            entityData.set(FLYING,false);setNoGravity(false);
            setDeltaMovement(getDeltaMovement().multiply(.5,1,.5));
            return;
        }
        if(!target.getUUID().equals(observedTarget)) {
            observedTarget=target.getUUID();brain=newBrain();sightAge=0;unseenTicks=0;
            lastSeen=target.position();lastSeenTick=Long.MIN_VALUE;
        }
        if(carried==target && target.getVehicle()==this)targetVisible=true;
        else if(sightAge--<=0) { targetVisible=BorosNpcCombat.visible(this,target);sightAge=3; }
        if(tickCount%4==0)brain.observeProjectile(BorosNpcCombat.incomingProjectile(this));
        if(targetVisible){
            long now=level().getGameTime();
            observedTargetVelocity=lastSeenTick==now-1?target.position().subtract(lastSeen):target.getDeltaMovement();
            if(observedTargetVelocity.lengthSqr()>12*12)observedTargetVelocity=observedTargetVelocity.normalize().scale(12);
            lastSeen=target.position();lastSeenTick=now;unseenTicks=0;
        }else {unseenTicks++;observedTargetVelocity=Vec3.ZERO;}
        // An engaged opponent remains trackable through cover, within already loaded terrain.
        if(!targetVisible && ((ServerLevel)level()).getChunkSource().getChunkNow(
                target.blockPosition().getX()>>4,target.blockPosition().getZ()>>4)!=null)lastSeen=target.position();
        if(!targetVisible && (action()==Action.WATCH || action()==Action.TAUNT || action()==Action.ORBIT && unseenTicks==1
                || action()==Action.STANDOFF)){cancelAction();begin(Action.DASH,target);}
        Vec3 observedTo=(targetVisible?target.position():lastSeen).subtract(position());
        Vec3 observedVelocity=observedTargetVelocity;
        brain.observeOpponent(new BorosNpcBrain.V(observedTo.x,observedTo.y,observedTo.z),
                new BorosNpcBrain.V(observedVelocity.x,observedVelocity.y,observedVelocity.z));
        brain.observeAirborne(!target.onGround() && !target.isInWater());
        brain.observeSwing(target.swinging,targetVisible,distanceTo(target),combatTicks+1);
        idleTicks=0;combatTicks++;
        if(form()==0 && action()!=Action.RELEASE && (armorDamage>getMaxHealth()*BorosNpcRules.ARMOR_LOSS_SHARE
                || BorosNpcRules.releaseArmor(getHealth(),getMaxHealth()))) {
            cancelAction();begin(Action.RELEASE,target);
        }
        if(form()==0 && (action()==Action.WATCH || action()==Action.TAUNT || action()==Action.ORBIT || action()==Action.IDLE)) {
            Action reaction=brain.armoredReaction(situation(target));
            if(reaction!=Action.IDLE){cancelAction();begin(reaction,target);}
        }
        if(form()==0 && action()==Action.TAUNT && (!targetVisible || !BorosNpcRules.canTaunt(distanceTo(target)))) {
            cancelAction();begin(targetVisible?Action.STANDOFF:Action.ORBIT,target);
        }
        if(action()!=Action.CSRC && getHealth()/getMaxHealth()<.10 && brain.wantsUltimate(situation(target))) {
            cancelAction();begin(Action.CSRC,target);
        }
        Action survival=brain.survivalReaction(situation(target),action());
        if(survival!=Action.IDLE){cancelAction();begin(survival,target);}
        int age=(int)actionAge(0);
        if(action()!=Action.IDLE && age>=brain.recoveryEnd(action(),form())) {
            if(action()==Action.CSRC){setForm(1);exhaustedUntil=level().getGameTime()+BorosConfig.EXHAUSTED_COOLDOWN_TICKS;}
            previous=action();setAction(Action.IDLE);
        }
        if(action()==Action.IDLE) {
            if(form()==0 && armorDamage>getMaxHealth()*BorosNpcRules.ARMOR_LOSS_SHARE)begin(Action.RELEASE,target);
            else {
                begin(brain.decide(situation(target)),target);
            }
            age=0;
        }
        Action action=action();
        int contact=BorosNpcRules.contact(action,form());
        if(action!=Action.CSRC && !(action==Action.CHEST_BEAM && !BorosNpcRules.tracksShot(action,age,form())) && (age<contact || action==Action.DASH || action==Action.INTERCEPT || action==Action.RUSH
                || action==Action.ORBIT || action==Action.STANDOFF || action==Action.BACKSTEP || action==Action.SIDESTEP || action==Action.WATCH || action==Action.TAUNT || action==Action.GUARD))face(target,action==Action.CHEST_BEAM?8:action==Action.WATCH || action==Action.TAUNT?12:(float)com.onepunchcrafts.runtime.combat.BorosNpcAim.trackingTurn(form()));
        if((action==Action.ENERGY_BLAST || action==Action.CHEST_BEAM) && BorosNpcRules.tracksShot(action,age,form()) && targetVisible) {
            Vec3 center=target.getBoundingBox().getCenter();
            var point=com.onepunchcrafts.runtime.combat.BorosNpcAim.shotTarget(
                    new BorosNpcBrain.V(center.x,center.y,center.z),
                    new BorosNpcBrain.V(observedTargetVelocity.x,observedTargetVelocity.y,observedTargetVelocity.z),
                    contact-age);
            Vec3 predicted=new Vec3(point.x(),point.y(),point.z());
            lockedShotTarget=predicted;
            lockedAim=predicted.subtract(position().add(0,getBbHeight()*.60,0)).normalize();
        }
        if(action==Action.TAUNT && age==6 && BorosNpcRules.canTaunt(distanceTo(target)))
            level().playSound(null,blockPosition(),SoundEvents.EVOKER_CELEBRATE,SoundSource.HOSTILE,.45f,.55f);
        if(action.hits(age)) {
            // Resolve contact after this tick's physical lunge, not at its old position.
            pendingContact=action;pendingContactAge=age;pendingContactTick=level().getGameTime();
        }
        if(action==Action.GRAB_DRIVE && age==action.contact) {
            pendingContact=action;pendingContactAge=age;pendingContactTick=level().getGameTime();
        }
        if(BorosNpcRules.shotHits(action,age,form())) {
            boolean firstPulse=age==contact;
            if(firstPulse)lockedAim=lockedShotTarget.subtract(position().add(0,getBbHeight()*.60,0)).normalize();
            BorosNpcCombat.beam(this,action==Action.CHEST_BEAM,firstPulse);
        }
        if(action==Action.RELEASE && age==action.contact)setForm(1);
        if(action==Action.METEORIC_BURST && age==action.contact)setForm(2);
        if(action==Action.REGENERATE && age>0) {
            heal((float)(getMaxHealth()*com.onepunchcrafts.runtime.combat.BorosNpcSurvival.REGEN_SHARE
                    /(com.onepunchcrafts.runtime.combat.BorosNpcSurvival.REGEN_TICKS-1)));
            if(age%5==0)((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                    getX(),getY()+1.2,getZ(),4,.4,.7,.4,.02);
        }
        moveForCombat(target,action,age);
    }
    private BorosNpcRules.Situation situation(LivingEntity target) {
        return new BorosNpcRules.Situation(form(),getHealth()/getMaxHealth(),distanceTo(target),energy(),
                targetVisible,target.swinging,level().getGameTime()-lastDamage<60,
                level().getGameTime()-lastRegen<240,ultimateUsed,exchanges,combatTicks,decision+1,previous);
    }
    private void begin(Action action,LivingEntity target) {
        if(action==Action.METEORIC_BURST && energy()<100_000_000f){action=Action.JAB;}
        float cost=switch(action){case ENERGY_BLAST->BorosConfig.ENERGY_BLAST_COST;
            case CHEST_BEAM->BorosConfig.ROARING_CANNON_COST;case REGENERATE->BorosConfig.ACTIVE_REGEN_COST;default->0;};
        if(cost>energy() || level().getGameTime()<exhaustedUntil && cost>0)action=Action.DASH;
        else energy(energy()-cost);
        decision++;setAction(action);brain.started(action);face(target,180);
        Vec3 prediction=target.getBoundingBox().getCenter().add(observedTargetVelocity.scale(3));
        lockedShotTarget=prediction;
        lockedAim=prediction.subtract(position().add(0,getBbHeight()*.60,0)).normalize();
        if(lockedAim.lengthSqr()<1e-6)lockedAim=getLookAngle();
        if(action==Action.REGENERATE)lastRegen=level().getGameTime();
        if(action==Action.CSRC) {
            if(form()!=2)setForm(2);
            float power=Mth.clamp(energy()/BorosNpcRules.ENERGY,.4f,1);
            energy(0);ultimateUsed=true;setDeltaMovement(Vec3.ZERO);castPosition=position();
            long epoch=++castEpoch;
            BorosCollapsingStarCannon.castNpc((ServerLevel)level(),this,power,
                    ()->isAlive() && !isRemoved() && !restrained() && action()==Action.CSRC && castEpoch==epoch);
        }
        if(form()==0 && (action==Action.DASH || action==Action.SIDESTEP)) {
            level().playSound(null,blockPosition(),SoundEvents.PLAYER_ATTACK_SWEEP,SoundSource.HOSTILE,.8f,.65f);
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                    getX(),getY()+1,getZ(),8,.3,.6,.3,.05);
        }
        if(action==Action.RELEASE || action==Action.METEORIC_BURST || action==Action.REGENERATE)
            level().playSound(null,blockPosition(),action==Action.REGENERATE?SoundEvents.BEACON_POWER_SELECT:SoundEvents.ENDER_DRAGON_GROWL,
                    SoundSource.HOSTILE,1,action==Action.RELEASE?.7f:1.0f);
        else if(action==Action.ENERGY_BLAST || action==Action.CHEST_BEAM)
            level().playSound(null,blockPosition(),SoundEvents.WARDEN_SONIC_CHARGE,SoundSource.HOSTILE,.8f,action==Action.ENERGY_BLAST?1.4f:.8f);
    }
    private void setAction(Action action) {
        if(action!=Action.GRAB_DRIVE)releaseCarry(false);
        entityData.set(ACTION,action.ordinal());entityData.set(ACTION_AT,level().getGameTime());
    }
    private void cancelAction() {
        pendingContact=Action.IDLE;
        if(action()==Action.CSRC)level().broadcastEntityEvent(this,(byte)68);
        castEpoch++;previous=action();setAction(Action.IDLE);
    }
    private void setForm(int form) { setForm(form,true); }
    private void setForm(int form,boolean effects) {
        entityData.set(FORM,Mth.clamp(form,0,2));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(BorosNpcRules.attack(form()));
        getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(form()==2?.85:form()==1?.7:.55);
        setMaxUpStep(form()==2?3:2);
        boss.setName(Component.translatable("boss.onepunchcrafts.boros.form",getDisplayName(),
                Component.translatable("boss.onepunchcrafts.boros.form."+form())));
        boss.setColor(form()==2?BossEvent.BossBarColor.PINK:form()==1?BossEvent.BossBarColor.BLUE:BossEvent.BossBarColor.YELLOW);
        if(effects && !level().isClientSide) {
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.FLASH,getX(),getY()+1.3,getZ(),1,0,0,0,0);
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,getX(),getY()+1.3,getZ(),32,.6,1,.6,.2);
        }
    }
    private void face(LivingEntity target,float maxTurn) {
        Vec3 to=(targetVisible?target.getEyePosition():lastSeen.add(0,target.getEyeHeight(),0)).subtract(getEyePosition());
        var facing=com.onepunchcrafts.runtime.combat.BorosNpcAim.turn(getYRot(),getXRot(),
                new BorosNpcBrain.V(to.x,to.y,to.z),maxTurn);
        setYRot((float)facing.yaw());setXRot((float)facing.pitch());
        yHeadRot=getYRot();yBodyRot=getYRot();
    }
    private void moveForCombat(LivingEntity target,Action action,int age) {
        Vec3 observed=targetVisible?target.position():lastSeen;
        Vec3 to=observed.subtract(position());
        var feet=getBoundingBox().move(0,-.08,0);
        boolean supported=BorosNpcTerrain.loadedArea(this,feet) && !level().noCollision(this,feet);
        boolean flight=com.onepunchcrafts.runtime.combat.BorosNpcGrounding.flight(flying(),form(),true,supported,
                to.y+(form()==0?brain.armoredAltitude(action):0));
        boolean burrowing=!targetVisible && action==Action.DASH && to.y< -2.5;
        if(burrowing)flight=true;
        entityData.set(FLYING,flight);setNoGravity(flight);
        var intent=brain.steer(action,age,form(),new BorosNpcBrain.V(to.x,to.y,to.z),
                new BorosNpcBrain.V(observedTargetVelocity.x,observedTargetVelocity.y,observedTargetVelocity.z),flight);
        Vec3 desired=new Vec3(intent.x(),intent.y(),intent.z());
        if(action==Action.GRAB_DRIVE && carried!=null) {
            entityData.set(FLYING,true);setNoGravity(true);getNavigation().stop();
            setDeltaMovement(Vec3.ZERO);return;
        }
        if(!flight)desired=new Vec3(desired.x,horizontalCollision && onGround()?.9:getDeltaMovement().y,desired.z);
        // Brake fully during committed poses; never preserve a stale downward velocity.
        Vec3 motion=action.rooted() || action==Action.GUARD || action==Action.REGENERATE
                ?new Vec3(0,flight?0:desired.y,0):getDeltaMovement().lerp(desired,form()==2?.8:.65);
        if(!targetVisible && unseenTicks>20 && !flight && (brain.blockedTicks()>4 || !getNavigation().isDone())) {
            if(tickCount%10==0)getNavigation().moveTo(lastSeen.x,lastSeen.y,lastSeen.z,1.3);
            var path=getNavigation().getPath();
            if(path!=null && !path.isDone()) {
                Vec3 next=path.getNextEntityPos(this).subtract(position());
                Vec3 horizontal=new Vec3(next.x,0,next.z);
                if(horizontal.lengthSqr()>.01)motion=horizontal.normalize().scale(Math.min(1.3,horizontal.length()))
                        .add(0,next.y>.5 && onGround()?.9:motion.y,0);
            }
        } else getNavigation().stop();
        Vec3 safe;
        if(burrowing) {
            // A deliberate descent opens its own body corridor; ordinary walking still preserves footing.
            Vec3 plunge=motion.length()>5?motion.normalize().scale(5):motion;
            safe=BorosNpcTerrain.driveStep(this,getBoundingBox(),plunge).motion();
        } else safe=BorosNpcTerrain.prepare(this,motion);
        if(!flight && onGround() && motion.horizontalDistanceSqr()>.025 && safe.horizontalDistanceSqr()<motion.horizontalDistanceSqr()*.1)
            safe=BorosNpcTerrain.prepare(this,new Vec3(motion.x,.9,motion.z));
        brain.observeMotion(motion.horizontalDistance(),safe.horizontalDistance());
        if(flight && brain.blockedTicks()>3 && !action.rooted()) {
            safe=BorosNpcTerrain.detour(this,motion,safe);
        }
        setDeltaMovement(safe);
        if(flight)fallDistance=0;
    }
    @Override public void lerpTo(double x,double y,double z,float yaw,float pitch,int steps,boolean teleport) {
        // Keep the carried player close to the server-authored vehicle position.
        super.lerpTo(x,y,z,yaw,pitch,action()==Action.GRAB_DRIVE || form()==0 && (action()==Action.DASH || action()==Action.SIDESTEP)?1:steps,teleport);
    }
    @Override public void travel(Vec3 input) {
        if(!level().isClientSide && carried!=null && action()==Action.GRAB_DRIVE && !restrained()) {
            driveCarry();calculateEntityAnimation(false);
        } else if(!level().isClientSide && flying() && !restrained()) {
            move(MoverType.SELF,getDeltaMovement());calculateEntityAnimation(false);
        } else super.travel(input);
        if(!level().isClientSide && pendingContact!=Action.IDLE) {
            Action contact=pendingContact;pendingContact=Action.IDLE;
            if(isAlive() && !restrained() && action()==contact && pendingContactTick==level().getGameTime()) {
                if(targetVisible && getTarget()!=null)
                    face(getTarget(),(float)com.onepunchcrafts.runtime.combat.BorosNpcAim.trackingTurn(form()));
                if(contact==Action.GRAB_DRIVE)tryGrab();
                else BorosNpcCombat.melee(this,contact,pendingContactAge);
            }
        }
        if(!level().isClientSide && carried!=null) {
            int age=(int)actionAge(0);
            if(com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.impact(age) && lastCarryBeat!=age) {
                lastCarryBeat=age;
                BorosNpcCombat.strikeVfx(this,carried,3);
                BorosNpcCombat.hit(this,carried,"drive_impact",BorosNpcRules.CROSS_MULTIPLIER,false);
                com.onepunchcrafts.minecraft.BorosNpcAudio.punch(this,carried.getBoundingBox().getCenter(),false);
                ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.CRIT,
                        carried.getX(),carried.getY()+1,carried.getZ(),5,.2,.3,.2,.1);
                if(tickCount-lastPunchFrame>=12){lastPunchFrame=tickCount;carryImpact();}
            }
            if(age>=com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.THROW)releaseCarry(true);
        }
    }
    private void driveCarry() {
        if(driveMotion==null){finishDrive();return;}
        var flatHeading=driveMotion.horizontal();
        Vec3 flat=new Vec3(flatHeading.x(),0,flatHeading.z());
        double planarFraction=Math.max(.08,driveDirection.horizontalDistance());
        var probe=net.minecraft.core.BlockPos.containing(position().add(flat.scale(8*planarFraction)));
        // Predict only the footprint needed ahead; requests never define movement destinations.
        for(int ahead=8;ahead<=24;ahead+=8) {
            var predicted=net.minecraft.core.BlockPos.containing(position().add(flat.scale(ahead*planarFraction)));
            prepareDriveChunk(predicted.getX()>>4,predicted.getZ()>>4,true);
        }
        driveCanWait=false;
        if(!prepareDriveChunk(probe.getX()>>4,probe.getZ()>>4)) {
            if(!driveCanWait || ++driveLoadWait>com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.LOAD_WAIT_TICKS)finishDrive();
            setDeltaMovement(Vec3.ZERO);return;
        }
        Integer capturedGround=driveGround(probe);
        if(capturedGround==null){finishDrive();return;}
        var heading=driveMotion.direction(capturedGround,getY(),driveCenter.y,
                level().getMinBuildHeight(),level().getMaxBuildHeight());
        Vec3 direction=new Vec3(heading.x(),heading.y(),heading.z());
        double requestedSpeed=com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.speed((int)actionAge(0));
        double remaining=requestedSpeed;
        Vec3 start=position(),waterHit=null;int broken=0;
        for(int step=0;step<16 && remaining>.001 && carried!=null;step++) {
            Vec3 requested=direction.scale(Math.min(5,remaining));
            var anchor=com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.anchor(
                    new BorosNpcBrain.V(getX(),getY(),getZ()),new BorosNpcBrain.V(direction.x,direction.y,direction.z),carried.getMyRidingOffset());
            var victim=carried.getBoundingBox().move(new Vec3(anchor.x(),anchor.y(),anchor.z()).subtract(carried.position()));
            var body=getBoundingBox().minmax(victim);
            // Match driveStep's .2 margin plus loadedArea's one-block neighbor guard.
            if(!insideDriveArena(body.expandTowards(requested).inflate(1.25))) {
                // Never bounce back at a boundary or pick a nearby inward point.
                if(!driveCanWait || ++driveLoadWait>com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.LOAD_WAIT_TICKS)finishDrive();
                setDeltaMovement(Vec3.ZERO);return;
            }
            var result=BorosNpcTerrain.driveStep(this,body,requested);
            Vec3 before=position();move(MoverType.SELF,result.motion());
            double moved=position().distanceTo(before);broken+=result.broken();remaining-=requested.length();
            var fluidPos=net.minecraft.core.BlockPos.containing(position().add(0,1.3,0));
            var chunk=((ServerLevel)level()).getChunkSource().getChunkNow(fluidPos.getX()>>4,fluidPos.getZ()>>4);
            if(chunk!=null && chunk.getFluidState(fluidPos).is(net.minecraft.tags.FluidTags.WATER))waterHit=position().add(0,1.3,0);
            if(moved<requested.length()*.95) {
                // Retry the current momentum briefly; blocked terrain never creates a short U-turn.
                break;
            }
        }
        if(carried==null || driveMotion==null || action()!=Action.GRAB_DRIVE)return;
        driveLoadWait=0;
        Vec3 movement=position().subtract(start);
        driveDirection=direction;
        driveMotion.travelled(movement.length(),(int)actionAge(0));
        driveStalled=movement.length()<Math.max(.1,requestedSpeed*.35)?driveStalled+1:0;
        if(driveStalled>=8){finishDrive();return;}
        if(movement.lengthSqr()>.001) {
            float yaw=(float)Math.toDegrees(Math.atan2(-direction.x,direction.z));
            setYRot(yaw);yHeadRot=yaw;yBodyRot=yaw;
            setXRot((float)-Math.toDegrees(Math.asin(direction.y)));
        }
        setDeltaMovement(movement);fallDistance=0;
        if(tickCount%2==0)com.onepunchcrafts.network.NetworkRegister.sendToNearby((ServerLevel)level(),position(),192,
                new com.onepunchcrafts.network.packet.BorosFlightVfxPacket(getId(),position().add(0,1.3,0),movement,
                        (float)movement.length(),form(),true,start,java.util.List.of(),java.util.List.of()));
        if(carried!=null)carried.fallDistance=0;
        if(broken>0 && tickCount-lastDriveFrame>=8) {
            lastDriveFrame=tickCount;carryImpact();
            if(carried!=null)BorosNpcCombat.strikeVfx(this,carried,2);
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,getX(),getY()+1,getZ(),10,.5,.5,.5,.2);
        }
        if(waterHit!=null && tickCount%8==0) {
            level().playSound(null,net.minecraft.core.BlockPos.containing(waterHit),SoundEvents.GENERIC_SPLASH,SoundSource.HOSTILE,1.5f,.6f);
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH,waterHit.x,waterHit.y,waterHit.z,12,.8,.6,.8,.4);
        }
    }
    private void finishDrive() {
        releaseCarry(true);previous=Action.GRAB_DRIVE;setAction(Action.IDLE);setDeltaMovement(Vec3.ZERO);
    }
    private void clearDriveTickets() {
        if(level() instanceof ServerLevel server)for(long key:driveRequested)
            server.getChunkSource().removeRegionTicket(DRIVE_TICKET,new net.minecraft.world.level.ChunkPos(key),0,getUUID());
        driveRequested.clear();
    }
    private boolean prepareDriveChunk(int x,int z){return prepareDriveChunk(x,z,false);}
    private boolean prepareDriveChunk(int x,int z,boolean speculative) {
        var source=((ServerLevel)level()).getChunkSource();
        long key=net.minecraft.world.level.ChunkPos.asLong(x,z);
        var cached=source.getChunkNow(x,z);
        if(cached!=null) {
            if(driveChunks.add(key) && driveHeights.size()<512) {
                int[] heights=new int[256];
                for(int a=0;a<16;a++)for(int b=0;b<16;b++)
                    heights[a*16+b]=cached.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,a,b)+1;
                driveHeights.put(key,heights);
            }
            return true;
        }
        if(carried==null)return false;
        driveCanWait|=driveRequested.contains(key) || driveRequested.size()<com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.EXTRA_CHUNKS;
        if(driveRequested.contains(key))return false;
        long pending=driveRequested.stream().filter(k->source.getChunkNow(net.minecraft.world.level.ChunkPos.getX(k),net.minecraft.world.level.ChunkPos.getZ(k))==null).count();
        if(com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.mayRequestChunk(driveRequested.size(),pending)
                && (!speculative || pending==0)) {
            driveRequested.add(key);
            // A ticket schedules loading; never wait for its future on the server thread.
            source.addRegionTicket(DRIVE_TICKET,new net.minecraft.world.level.ChunkPos(x,z),0,getUUID());
        }
        return false;
    }
    private Integer driveGround(net.minecraft.core.BlockPos pos) {
        int[] heights=driveHeights.get(net.minecraft.world.level.ChunkPos.asLong(pos.getX()>>4,pos.getZ()>>4));
        return heights==null?null:heights[(pos.getX()&15)*16+(pos.getZ()&15)];
    }
    private boolean insideDriveArena(net.minecraft.world.phys.AABB box) {
        driveCanWait=false;
        if(!com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.insideArena(box.minX,box.minZ,box.maxX,box.maxZ,
                new BorosNpcBrain.V(driveCenter.x,driveCenter.y,driveCenter.z)))return false;
        for(int x=Mth.floor(box.minX)>>4;x<=Mth.floor(box.maxX)>>4;x++)
            for(int z=Mth.floor(box.minZ)>>4;z<=Mth.floor(box.maxZ)>>4;z++) {
                if(!prepareDriveChunk(x,z))return false;
            }
        return true;
    }
    private void tryGrab() {
        LivingEntity target=getTarget();
        boolean valid=target!=null && BorosNpcCombat.opponent(this,target) && !target.isPassenger()
                && distanceToSqr(target)<4.2*4.2 && BorosNpcCombat.visible(this,target)
                && target.position().subtract(position()).normalize().dot(getLookAngle())>.3;
        if(valid && target.startRiding(this,true)) {
            grappleEscape.clear();
            driveCenter=position();driveStalled=0;lastPunchFrame=-1000;
            driveRoute=com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.chooseRoute(random.nextInt(100));
            clearDriveTickets();driveLoadWait=0;
            driveChunks.clear();driveHeights.clear();
            int cx=blockPosition().getX()>>4,cz=blockPosition().getZ()>>4;
            for(int x=cx-4;x<=cx+4;x++)for(int z=cz-4;z<=cz+4;z++) {
                if(((ServerLevel)level()).getChunkSource().getChunkNow(x,z)!=null)
                    driveChunks.add(net.minecraft.world.level.ChunkPos.asLong(x,z));
            }
            // At most 81 cached heightmaps (20,736 integer heights); excavation cannot lower this reference.
            for(long key:driveChunks) {
                var cached=((ServerLevel)level()).getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(key),net.minecraft.world.level.ChunkPos.getZ(key));
                if(cached==null)continue;
                int[] heights=new int[256];
                for(int x=0;x<16;x++)for(int z=0;z<16;z++)
                    // ChunkAccess returns the occupied block Y; the route uses the first free Y.
                    heights[x*16+z]=cached.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,x,z)+1;
                driveHeights.put(key,heights);
            }
            driveMotion=new com.onepunchcrafts.runtime.combat.BorosGrabMotion(random.nextLong(),getYRot(),driveRoute);
            carried=target;entityData.set(IMPACT_TARGET,target.getId());lastCarryBeat=-1;driveDirection=new Vec3(-Math.sin(Math.toRadians(getYRot())),0,Math.cos(Math.toRadians(getYRot())));
            BorosNpcCombat.hit(this,target,"grab",.7,false);carryImpact(true);recordExchange(true);
        } else {recordExchange(false);setAction(Action.IDLE);}
    }
    private void carryImpact(){carryImpact(false);}
    private void carryImpact(boolean force) {
        if(!force && tickCount-lastCarryFlash<8)return;
        lastCarryFlash=tickCount;
        level().broadcastEntityEvent(this,(byte)69);
        level().playSound(null,blockPosition(),SoundEvents.GENERIC_EXPLODE,SoundSource.HOSTILE,1,.85f);
    }
    private void releaseCarry(boolean launch) {
        clearDriveTickets();
        LivingEntity target=carried;carried=null;grappleEscape.clear();driveHeights.clear();driveMotion=null;
        if(!level().isClientSide && action()==Action.GRAB_DRIVE) {
            // Do not re-enter setAction: it calls releaseCarry while changing actions.
            previous=Action.GRAB_DRIVE;pendingContact=Action.IDLE;
            entityData.set(ACTION,Action.IDLE.ordinal());entityData.set(ACTION_AT,level().getGameTime());
            entityData.set(IMPACT_TARGET,-1);setDeltaMovement(Vec3.ZERO);
        }
        if(target==null)return;
        if(target.getVehicle()==this)target.stopRiding();
        if(launch && target.isAlive()) {
            var throwVelocity=com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.launch(form(),
                    new BorosNpcBrain.V(driveDirection.x,driveDirection.y,driveDirection.z).unit());
            setDeltaMovement(Vec3.ZERO);
            BorosNpcCombat.strikeVfx(this,target,4);
            com.onepunchcrafts.minecraft.BorosNpcAudio.punch(this,target.position(),true);
            BorosNpcCombat.hitExact(this,target,"drive_throw",com.onepunchcrafts.runtime.combat.BorosThrowRules.DAMAGE,false);
            if(target.isAlive())com.onepunchcrafts.minecraft.BorosThrowSystem.start(this,target,
                    new Vec3(throwVelocity.x(),throwVelocity.y(),throwVelocity.z()));brain.hit(Action.GRAB_DRIVE,true);carryImpact(true);
        }
    }
    @Override public double getPassengersRidingOffset(){return com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.RIDE_HEIGHT;}
    @Override protected void positionRider(net.minecraft.world.entity.Entity passenger,net.minecraft.world.entity.Entity.MoveFunction move) {
        if(hasPassenger(passenger)) {
            Vec3 look=getLookAngle();
            var anchor=com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.anchor(
                    new BorosNpcBrain.V(getX(),getY(),getZ()),new BorosNpcBrain.V(look.x,look.y,look.z),passenger.getMyRidingOffset());
            Vec3 destinationFeet=new Vec3(anchor.x(),anchor.y(),anchor.z());
            Vec3 delta=destinationFeet.subtract(passenger.position());
            var destination=passenger.getBoundingBox().move(delta);
            if(!level().isClientSide && (!BorosNpcTerrain.loadedArea(this,destination) || !level().noCollision(passenger,destination))) {
                releaseCarry(false);return;
            }
            move.accept(passenger,anchor.x(),anchor.y(),anchor.z());
        }
    }
    public void recordExchange(boolean connected) {
        exchanges++;brain.hit(action(),connected);
    }
    public boolean counterStrike(){return brain.counter();}
    @Override public boolean hurt(DamageSource source,float amount) {
        if(level().isClientSide || !Float.isFinite(amount) || amount<=0)return false;
        float raw=amount;
        // Directional guard reduces a real incoming attack; it grants no invulnerability.
        if(action()==Action.GUARD && source.getEntity()!=null && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            Vec3 toward=source.getEntity().position().subtract(position()).normalize();
            if(toward.dot(getLookAngle())>.25)amount*=.35f;
        }
        boolean projected=source.getEntity() instanceof LivingEntity attacker && MinecraftDamageAdapter.activeStrike(attacker,this)!=null;
        if(!projected && amount<1.0e12f && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            amount=(float)Math.min(amount*(form()==2?.65:form()==1?.75:.55),BorosMitigationInterceptor.MAX_DAMAGE_PER_HIT);
        float healthBefore=getHealth();
        boolean accepted=super.hurt(source,amount);
        if(accepted) {
            brain.hurt();lastDamage=level().getGameTime();
            if(form()==0)armorDamage=Math.max(armorDamage,getMaxHealth()-getHealth());
            if(source.getEntity() instanceof LivingEntity attacker && BorosNpcCombat.opponent(this,attacker))setTarget(attacker);
            if(carried!=null && source.getEntity()==carried && grappleEscape.hit(level().getGameTime(),
                    Math.max(0,healthBefore-getHealth()),getMaxHealth()))cancelAction();
            if(isAlive() && raw>getMaxHealth()*.025f && (action()==Action.CSRC || action()==Action.REGENERATE))cancelAction();
        }
        return accepted;
    }
    @Override public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getAddEntityPacket() {
        return net.minecraftforge.network.NetworkHooks.getEntitySpawningPacket(this);
    }
    @Override public boolean causeFallDamage(float distance,float multiplier,DamageSource source) { return false; }
    @Override protected boolean shouldDespawnInPeaceful(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public void startSeenByPlayer(ServerPlayer player){super.startSeenByPlayer(player);boss.addPlayer(player);}
    @Override public void stopSeenByPlayer(ServerPlayer player){super.stopSeenByPlayer(player);boss.removePlayer(player);}
    @Override public void remove(RemovalReason reason){
        releaseCarry(false);castEpoch++;
        if(level().isClientSide && action()==Action.CSRC)
            net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                    ()->()->com.onepunchcrafts.client.render.BorosCsrcVfxRenderer.cancelCharge(getId()));
        boss.removeAllPlayers();super.remove(reason);
    }
    @Override protected SoundEvent getHurtSound(DamageSource source){return SoundEvents.PLAYER_HURT;}
    @Override protected SoundEvent getDeathSound(){return SoundEvents.ENDER_DRAGON_DEATH;}
    @Override public void addAdditionalSaveData(CompoundTag tag){
        super.addAdditionalSaveData(tag);tag.putInt("BorosForm",form());tag.putFloat("BorosEnergy",energy());
        tag.putFloat("BorosArmorDamage",armorDamage);tag.putLong("BorosExhaustedUntil",exhaustedUntil);
        tag.putBoolean("BorosUltimateUsed",ultimateUsed);
    }
    @Override public void readAdditionalSaveData(CompoundTag tag){
        super.readAdditionalSaveData(tag);
        double oldMaximum=getMaxHealth(),healthScale=1;
        if(getAttribute(Attributes.MAX_HEALTH).getBaseValue()!=BorosNpcRules.HEALTH) {
            double share=oldMaximum>0?getHealth()/oldMaximum:1;
            getAttribute(Attributes.MAX_HEALTH).setBaseValue(BorosNpcRules.HEALTH);
            healthScale=getMaxHealth()/Math.max(1,oldMaximum);setHealth((float)(getMaxHealth()*share));
        }
        brain=newBrain();setForm(Mth.clamp(tag.getInt("BorosForm"),0,2),false);
        if(tag.contains("BorosEnergy"))energy(tag.getFloat("BorosEnergy"));
        armorDamage=Float.isFinite(tag.getFloat("BorosArmorDamage"))?Mth.clamp((float)(tag.getFloat("BorosArmorDamage")*healthScale),0,getMaxHealth()):0;
        exhaustedUntil=tag.getLong("BorosExhaustedUntil");ultimateUsed=tag.getBoolean("BorosUltimateUsed");
        setAction(Action.IDLE);entityData.set(FLYING,false);setNoGravity(false);
    }
    @Override public void handleEntityEvent(byte event){
        if(event==68)net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                ()->()->com.onepunchcrafts.client.render.BorosCsrcVfxRenderer.cancelCharge(getId()));
        else if(event==69)net.minecraftforge.fml.DistExecutor.unsafeRunWhenOn(net.minecraftforge.api.distmarker.Dist.CLIENT,
                ()->()->com.onepunchcrafts.client.render.BorosImpactFrames.trigger(this));
        else super.handleEntityEvent(event);
    }
}
