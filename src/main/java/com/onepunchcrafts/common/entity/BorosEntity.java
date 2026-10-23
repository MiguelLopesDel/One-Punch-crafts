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
import com.onepunchcrafts.runtime.combat.BorosRegeneration;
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
    /** Game time he was last torn apart; clients play the burst and re-forming from it. */
    private static final EntityDataAccessor<Long> TORN_AT=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.LONG);
    /** Ticks the current blow holds its wind-up (BorosNpcRules.windupHold); the model reads it too. */
    private com.onepunchcrafts.runtime.combat.BorosOpponentTier opponentTier=com.onepunchcrafts.runtime.combat.BorosOpponentTier.RIVAL;
    private static final EntityDataAccessor<Integer> HOLD=SynchedEntityData.defineId(BorosEntity.class,EntityDataSerializers.INT);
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
    /**
     * Patience with weak opponents (mobs, powerless players): armored Boros stays calm while this is
     * below his own threshold of two to four minutes of fighting them, then is irritated and hunts them
     * down. A minute without any opponent calms him again.
     */
    private int weakCombatTicks;
    private boolean irritated;
    private static final int CALM_AFTER_IDLE=1200;
    private int irritationThreshold(){return 2400+(int)Math.floorMod(getUUID().getLeastSignificantBits(),2401L);}
    private boolean ultimateUsed;
    /** The tick he entered Meteoric Burst, while he is in it. */
    private long burstSince=Long.MIN_VALUE;
    private int rebuildTicks;
    private com.onepunchcrafts.compat.encounter.EncounterOrders orders=com.onepunchcrafts.compat.encounter.EncounterOrders.FIGHT;
    /** Bosses a playbook told him to leave alone, until the given game time. */
    private final java.util.Map<java.util.UUID,Long> ignoredUntil=new java.util.HashMap<>();
    private static final int IGNORE_TICKS=600;
    private int nextSideStrike,nextPoke;
    private static final int POKE_INTERVAL=100;
    /** His memory of each boss fight (what he said, when it began), for the encounter playbooks. */
    private final java.util.Map<java.util.UUID,com.onepunchcrafts.compat.encounter.EncounterMemory> encounters=
            new java.util.LinkedHashMap<>(){@Override protected boolean removeEldestEntry(java.util.Map.Entry<java.util.UUID,com.onepunchcrafts.compat.encounter.EncounterMemory> e){return size()>8;}};
    private com.onepunchcrafts.compat.encounter.EncounterMemory encounter(LivingEntity boss) {
        return encounters.computeIfAbsent(boss.getUUID(),id->new com.onepunchcrafts.compat.encounter.EncounterMemory(id,level().getGameTime()));
    }
    /** Players this close hear him, each in their own language. */
    private static final double SPEECH_RANGE=128;
    private void say(String key) {
        var line=Component.translatable("chat.onepunchcrafts.npc_says",getDisplayName(),Component.translatable(key));
        for(ServerPlayer player:((ServerLevel)level()).players())
            if(!(player instanceof com.onepunchcrafts.compat.encounter.EncounterDecoy) && player.distanceToSqr(this)<=SPEECH_RANGE*SPEECH_RANGE)
                player.sendSystemMessage(line);
    }
    private static final int LATCH_TICKS=60,LATCH_COOLDOWN=240;
    private static final double LATCH_RANGE=24;
    private long latchUntil,nextLatch;
    /** Clinging to a big flier's nearest part and pummelling it with his rush; thrown clear at the end. */
    private void latch(LivingEntity boss) {
        long tick=level().getGameTime();
        net.minecraft.world.entity.Entity hold=boss;double best=Double.MAX_VALUE;
        if(boss.isMultipartEntity() && boss.getParts()!=null)
            for(var part:boss.getParts()){double d=part.distanceToSqr(this);if(d<best){best=d;hold=part;}}
        Vec3 grip=hold.getBoundingBox().getCenter();
        Vec3 side=position().subtract(grip).multiply(1,0,1);
        side=side.lengthSqr()<1e-4?new Vec3(1,0,0):side.normalize();
        Vec3 spot=grip.add(side.scale(hold.getBbWidth()*.5+.8)).subtract(0,getBbHeight()*.5,0);
        entityData.set(FLYING,true);setNoGravity(true);fallDistance=0;
        Vec3 to=spot.subtract(position());
        if(to.length()<4) {
            // Holding on: he goes wherever the part goes, however the boss moves it.
            setPos(spot.x,spot.y,spot.z);setDeltaMovement(boss.getDeltaMovement());to=Vec3.ZERO;
        } else setDeltaMovement(to.normalize().scale(Math.min(3.5,to.length()*.5)));
        Vec3 look=grip.subtract(getEyePosition());
        float yaw=(float)(Mth.atan2(look.z,look.x)*(180/Math.PI))-90;setYRot(yaw);yHeadRot=yaw;yBodyRot=yaw;
        if(action()!=Action.RUSH || actionAge(0)>=Action.RUSH.duration)setAction(Action.RUSH);
        int age=(int)actionAge(0);
        if(to.length()<3 && Action.RUSH.hits(age)) {
            BorosNpcCombat.strikeVfx(this,boss,com.onepunchcrafts.runtime.combat.BorosStrikeMesh.style(Action.RUSH,age,false));
            com.onepunchcrafts.minecraft.BorosNpcAudio.punch(this,grip,age==18);
            BorosNpcCombat.hit(this,boss,"latch_"+age,age==18?com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_KICK
                    :com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_JAB,false);
        }
        if(tick+1>=latchUntil) {
            latchUntil=0;setAction(Action.IDLE);
            setDeltaMovement(side.scale(1.6).add(0,.7,0));
        }
    }
    /** Draws the attacks of a boss that only fights players (EncounterDecoy), while its playbook asks for it. */
    private com.onepunchcrafts.compat.encounter.EncounterDecoy decoy;
    private void keepDecoy() {
        boolean wanted=isAlive() && getTarget()!=null && getTarget().isAlive() && orders.provoke();
        if(decoy!=null && (!wanted || !decoy.usable())){decoy.discard();decoy=null;}
        if(wanted && decoy==null)decoy=com.onepunchcrafts.compat.encounter.EncounterDecoy.spawn(this);
        if(decoy!=null)decoy.follow();
    }
    private boolean ultimateApproved,fleeAfterTear,meteoricApproved;
    /** Measures the exchange with his opponent, to know when to resort to Meteoric Burst. */
    private final com.onepunchcrafts.runtime.combat.BorosMeteoricDecision meteoric=new com.onepunchcrafts.runtime.combat.BorosMeteoricDecision();
    /** Damage one of his blows took off his opponent. */
    public void dealt(double amount){meteoric.dealt(level().getGameTime(),amount);}
    private final com.onepunchcrafts.runtime.combat.BorosUltimateDecision ultimate=new com.onepunchcrafts.runtime.combat.BorosUltimateDecision();
    private final com.onepunchcrafts.runtime.combat.BorosBarrageSense barrage=new com.onepunchcrafts.runtime.combat.BorosBarrageSense();
    private long lastRegen=Long.MIN_VALUE/2,exhaustedUntil,lastDamage=Long.MIN_VALUE/2;
    private long castEpoch;
    private Vec3 lockedAim=new Vec3(0,0,1);

    public BorosEntity(EntityType<? extends Monster> type,Level level) {
        super(type,level);brain=newBrain();xpReward=250;setPersistenceRequired();setMaxUpStep(1.6f);
    }
    private BorosNpcBrain newBrain(){
        return new BorosNpcBrain(getUUID().getMostSignificantBits()^getUUID().getLeastSignificantBits());
    }
    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH,BorosNpcRules.HEALTH)
                .add(Attributes.ATTACK_DAMAGE,com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_ATTACK).add(Attributes.MOVEMENT_SPEED,.32)
                .add(Attributes.FOLLOW_RANGE,256).add(Attributes.KNOCKBACK_RESISTANCE,.55)
                .add(Attributes.ATTACK_KNOCKBACK,1);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();entityData.define(FORM,0);entityData.define(ACTION,Action.IDLE.ordinal());
        entityData.define(ACTION_AT,0L);entityData.define(FLYING,false);entityData.define(ENERGY,BorosNpcRules.ENERGY);entityData.define(IMPACT_TARGET,-1);
        entityData.define(TORN_AT,Long.MIN_VALUE/2);entityData.define(HOLD,0);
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
    /** Ticks since he was torn apart (negative before any tear); the rebuild animation runs while it is short. */
    public float tearAge(float partial) { return (float)(level().getGameTime()-entityData.get(TORN_AT))+partial; }
    public float actionAge(float partial) {
        return BorosNpcRules.authoredAge(action(),(float)(level().getGameTime()-entityData.get(ACTION_AT))+partial,entityData.get(HOLD));
    }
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
        // Something that must not be carried (a dragon) is let go at once.
        if(!level().isClientSide && carried!=null && !com.onepunchcrafts.compat.encounter.EncounterPlaybooks.carriable(carried))releaseCarry(false);
        if(!level().isClientSide && carried!=null && com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.release(isAlive(),restrained(),action()==Action.GRAB_DRIVE,
                carried.isAlive(),carried.getVehicle()==this,carried.level()==level()))releaseCarry(false);
        if(level().isClientSide || !isAlive()) return;
        if(action()==Action.GRAB_DRIVE && com.onepunchcrafts.runtime.combat.BorosNpcGrappleRules.orphaned(
                (int)actionAge(0),carried!=null && carried.getVehicle()==this,pendingContact==Action.GRAB_DRIVE))cancelAction();
        long now=level().getGameTime();
        if(restrained()) {
            if(action()!=Action.IDLE) cancelAction();
            boolean hold=overVoid();
            entityData.set(FLYING,hold);setNoGravity(hold);
        }
        boss.setProgress(Mth.clamp(getHealth()/getMaxHealth(),0,1));
        if(!restrained()) {
            if(now>=exhaustedUntil && action()!=Action.CSRC) {
                if(form()==2) {
                    energy(energy()-BorosConfig.METEORIC_BURST_TICK_COST);
                    if(energy()<=0){setForm(1);cancelAction();}
                } else energy(energy()+energyRules.getRegenerationRate(energy()));
                if(getHealth()<getMaxHealth())regenerate(getMaxHealth()/com.onepunchcrafts.runtime.combat.BorosDamageRules.npcRegenDivisor(form()));
            }
        }
        if(rebuildTicks>0)rebuildStep();
        keepDecoy();
        guardAgainstVoid();
    }
    /** Regrows up to `wanted` health, paid with energy; returns what was regrown. */
    private float regenerate(float wanted) {
        float healed=(float)BorosRegeneration.affordable(Math.min(wanted,getMaxHealth()-getHealth()),energy());
        if(healed<=0)return 0;
        energy((float)(energy()-BorosRegeneration.cost(healed)));heal(healed);
        ultimate.regrew(level().getGameTime(),BorosRegeneration.cost(healed));
        return healed;
    }
    /** Torn apart: he re-forms from the eye within a second, as long as the energy lasts. */
    private void rebuildStep() {
        rebuildTicks--;
        float regrown=regenerate(getMaxHealth()/BorosRegeneration.REBUILD_TICKS);
        // Energy streams into the eye he re-forms from.
        var server=(ServerLevel)level();Vec3 eye=position().add(0,getBbHeight()*.86,0).add(getLookAngle().scale(.35));
        for(int i=0;i<8;i++) {
            Vec3 from=new Vec3(random.nextGaussian(),random.nextGaussian()*.8,random.nextGaussian()).normalize().scale(1.4+random.nextDouble());
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,eye.x+from.x,eye.y+from.y,eye.z+from.z,
                    0,-from.x,-from.y,-from.z,.22);
        }
        if(rebuildTicks>0 && regrown>0)return;
        rebuildTicks=0;
    }
    public boolean rebuilding(){return rebuildTicks>0;}
    /** Where he last stood on solid ground, to come back to if he ever nears the bottom of the world. */
    private Vec3 lastSafe;
    private boolean overVoidCache;
    private int overVoidCheckedAt=-100;
    /**
     * Nothing solid under him all the way down to the bottom of the world (the void), however high he is. An unloaded
     * column counts as ground: unknown is not void. Checked every 5 ticks.
     */
    private boolean overVoid() {
        if(tickCount-overVoidCheckedAt<5)return overVoidCache;
        overVoidCheckedAt=tickCount;
        int x=getBlockX(),z=getBlockZ(),floor=level().getMinBuildHeight();
        if(!level().hasChunk(x>>4,z>>4))return overVoidCache=false;
        // The column's surface: if it is below him, there is ground under him.
        int surface=level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        if(surface<=floor)return overVoidCache=true;
        int from=Math.min(getBlockY(),level().getMaxBuildHeight()-1);
        if(surface<=from)return overVoidCache=false;
        // Blocks above him (under an island): look below him.
        var cursor=new net.minecraft.core.BlockPos.MutableBlockPos(x,from,z);
        for(int y=from;y>=floor;y--) {
            cursor.setY(y);
            if(!level().getBlockState(cursor).getCollisionShape(level(),cursor).isEmpty())return overVoidCache=false;
        }
        return overVoidCache=true;
    }
    /**
     * Never into the void. Falling over nothing, he holds himself up; near the bottom of the world he is pushed back up
     * however he got there (his own flight included); past it, he returns to the last place with ground under him.
     */
    private void guardAgainstVoid() {
        double floor=level().getMinBuildHeight();
        if(onGround() || getY()>floor+16 && getY()<level().getMaxBuildHeight() && !overVoid())lastSafe=position();
        if(getY()<floor-8) {
            Vec3 safe=lastSafe!=null?lastSafe:new Vec3(getX(),floor+64,getZ());
            cancelAction();teleportTo(safe.x,safe.y+1,safe.z);setDeltaMovement(Vec3.ZERO);fallDistance=0;return;
        }
        if(getY()<floor+16) {
            entityData.set(FLYING,true);setNoGravity(true);fallDistance=0;
            Vec3 motion=getDeltaMovement();setDeltaMovement(motion.x*.5,Math.max(motion.y,.9),motion.z*.5);
            return;
        }
        if(!flying() && !isNoGravity() && getDeltaMovement().y<-.2 && overVoid()) {
            entityData.set(FLYING,true);setNoGravity(true);fallDistance=0;
            setDeltaMovement(getDeltaMovement().multiply(.4,0,.4).add(0,.6,0));
        }
    }
    private boolean ignored(LivingEntity creature) {
        Long until=ignoredUntil.get(creature.getUUID());
        if(until==null)return false;
        if(level().getGameTime()<until)return true;
        ignoredUntil.remove(creature.getUUID());return false;
    }
    /**
     * A playbook's side task: fly to what must be broken first (a boss's crystal) and smash it, or wait where
     * the playbook says until there is something to break.
     */
    private void sideTask() {
        var strike=orders.strike();
        // A place to stand is reached with his feet (some bosses only fight what is level with them); a thing to
        // break, with his body.
        boolean stand=orders.standAt()!=null;
        Vec3 goal=stand?orders.standAt():strike.position().add(0,strike.getBbHeight()*.5,0);
        if(action()!=Action.IDLE && action()!=Action.CROSS)cancelAction();
        if(action()==Action.CROSS && actionAge(0)>=Action.CROSS.duration)setAction(Action.IDLE);
        Vec3 to=goal.subtract(stand?position():position().add(0,getBbHeight()*.5,0));double distance=to.length();
        boolean arrived=distance<(stand?1.2:2.5);
        entityData.set(FLYING,true);setNoGravity(true);fallDistance=0;
        double speed=form()==2?3:form()==1?1.6:1;
        Vec3 motion=arrived?Vec3.ZERO:to.normalize().scale(Math.min(speed,distance*.5));
        setDeltaMovement(BorosNpcTerrain.prepare(this,motion));
        // Facing where he goes, and once there, whom he fights.
        net.minecraft.world.entity.Entity faced=strike!=null?strike:getTarget();
        Vec3 look=arrived && faced!=null?faced.position().subtract(position()):to;
        if(look.horizontalDistanceSqr()>1e-6) {
            float yaw=(float)(Mth.atan2(look.z,look.x)*(180/Math.PI))-90;
            setYRot(yaw);yHeadRot=yaw;yBodyRot=yaw;
        }
        double reach=strike==null?Double.MAX_VALUE:strike.getBoundingBox().getCenter().distanceTo(position().add(0,getBbHeight()*.5,0));
        // Within eight blocks his blow carries (a crystal behind its cage still feels the shockwave). From a
        // place to stand, only once he is there (a blow from the wrong side may not count).
        // Drawing a boss's attacks from afar: an energy shot at it every few seconds while he waits.
        var poke=orders.poke();
        if(poke instanceof LivingEntity provoked && arrived && tickCount>=nextPoke && BorosNpcCombat.visible(this,provoked)) {
            nextPoke=tickCount+POKE_INTERVAL;
            Vec3 at=provoked.getBoundingBox().getCenter();
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,at.x,at.y,at.z,30,1,1,1,.4);
            level().playSound(null,blockPosition(),SoundEvents.WARDEN_SONIC_BOOM,SoundSource.HOSTILE,.8f,1.6f);
            BorosNpcCombat.hit(this,provoked,"poke",com.onepunchcrafts.runtime.combat.BorosDamageRules.PLAYER_PROJECTION,true);
        }
        if(strike!=null && reach<8 && (!stand || arrived) && tickCount>=nextSideStrike) {
            setAction(Action.CROSS);nextSideStrike=tickCount+Action.CROSS.duration+2;
            strike.hurt(damageSources().mobAttack(this),(float)(getAttributeValue(Attributes.ATTACK_DAMAGE)*com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_CROSS));
            level().playSound(null,blockPosition(),SoundEvents.PLAYER_ATTACK_STRONG,SoundSource.HOSTILE,1.2f,.6f);
        }
    }
    /** The strongest in sight within RADIUS, or a strong one he senses (BorosRivalry.sensed) without sight. */
    private LivingEntity strongestRival() {
        double radius=com.onepunchcrafts.runtime.combat.BorosRivalry.RADIUS;
        return ((ServerLevel)level()).getEntitiesOfClass(LivingEntity.class,getBoundingBox().inflate(
                                com.onepunchcrafts.runtime.combat.BorosRivalry.SENSE_RADIUS,com.onepunchcrafts.runtime.combat.BorosRivalry.SENSE_HEIGHT,
                                com.onepunchcrafts.runtime.combat.BorosRivalry.SENSE_RADIUS),
                        p->BorosNpcCombat.huntTarget(this,p) && !ignored(p)
                                && com.onepunchcrafts.runtime.combat.BorosRivalry.sensed(p.getX()-getX(),p.getY()-getY(),p.getZ()-getZ()))
                .stream().sorted(java.util.Comparator.comparingDouble((LivingEntity p)->BorosNpcCombat.power(p)).reversed()
                        .thenComparingDouble(this::distanceToSqr))
                .filter(p->BorosNpcCombat.strong(p) || distanceToSqr(p)<=radius*radius)
                .limit(24).filter(p->BorosNpcCombat.strong(p) || BorosNpcCombat.visible(this,p)).findFirst().orElse(null);
    }
    /** Retreating, sidestepping or about to flee a tear: his energy propulsion carries him out of a barrage's hold. */
    public boolean breakingAway() {
        Action action=action();
        return fleeAfterTear || action==Action.BACKSTEP || action==Action.SIDESTEP;
    }
    /**
     * Blows that end him for good: Serious ones and the Collapsing Star Roaring Cannon disintegrate every
     * cell (and commands or the void are never resisted). Anything else he can regrow from.
     */
    private boolean definitive(DamageSource source) {
        if(source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(com.onepunchcrafts.common.damage.DamagesRegistry.CSRC))return true;
        var strike=source.getEntity() instanceof LivingEntity attacker?MinecraftDamageAdapter.activeStrike(attacker,this):null;
        return strike!=null && strike.tier()==com.onepunchcrafts.api.combat.DamageTier.SERIOUS;
    }
    @Override protected void customServerAiStep() {
        finishCast();
        if(restrained())return;
        LivingEntity target=getTarget();
        if(target!=null && (!BorosNpcCombat.opponent(this,target) || target.level()!=level() || !com.onepunchcrafts.runtime.combat.BorosRivalry.held(
                target.getX()-getX(),target.getY()-getY(),target.getZ()-getZ()))) {
            setTarget(null);target=null;
        }
        // He goes for the strongest opponent in reach, and leaves his current one only for a clearly stronger one.
        if(target==null && tickCount%10==0 || target!=null && tickCount%20==0) {
            LivingEntity rival=strongestRival();
            if(rival!=null && (target==null || rival!=target && com.onepunchcrafts.runtime.combat.BorosRivalry.prefer(
                    BorosNpcCombat.power(rival),BorosNpcCombat.power(target)))) {
                target=rival;setTarget(rival);
            }
        }
        // Bosses of other mods: their playbook says how to fight them by their own rules.
        if(target==null)orders=com.onepunchcrafts.compat.encounter.EncounterOrders.FIGHT;
        else if(tickCount%5==0) {
            orders=com.onepunchcrafts.compat.encounter.EncounterPlaybooks.orders(this,target,encounter(target));
            if(orders.speech()!=null)say(orders.speech());
        }
        if(target!=null && orders.disengage()) {
            ignoredUntil.put(target.getUUID(),level().getGameTime()+IGNORE_TICKS);
            orders=com.onepunchcrafts.compat.encounter.EncounterOrders.FIGHT;setTarget(null);target=null;
        }
        // Losing his armor comes first, whatever a playbook has him doing, and a transformation plays out in full.
        if(target!=null && form()==0 && action()!=Action.RELEASE && (armorDamage>getMaxHealth()*BorosNpcRules.ARMOR_LOSS_SHARE
                || BorosNpcRules.releaseArmor(getHealth(),getMaxHealth()))) {
            cancelAction();begin(Action.RELEASE,target);
        }
        boolean transforming=action()==Action.RELEASE || action()==Action.METEORIC_BURST;
        if(target!=null && orders.sideTask(target) && !casting() && !transforming) {
            latchUntil=0;sideTask();
            return;
        }
        // A big flier he would otherwise only chase: now and then he grabs on and pummels it.
        if(target!=null && orders.grapple() && !casting() && !transforming) {
            long tick=level().getGameTime();
            if(latchUntil>tick){latch(target);return;}
            if(tick>=nextLatch && distanceTo(target)<LATCH_RANGE && action()!=Action.RELEASE && action()!=Action.METEORIC_BURST) {
                latchUntil=tick+LATCH_TICKS;nextLatch=tick+LATCH_COOLDOWN;cancelAction();setAction(Action.RUSH);
                latch(target);return;
            }
        } else latchUntil=0;
        if(target==null) {
            if(++idleTicks>200){combatTicks=0;exchanges=0;ultimateUsed=false;}
            if(idleTicks>CALM_AFTER_IDLE){irritated=false;weakCombatTicks=0;}
            if(action()!=Action.IDLE)cancelAction();
            if(!onGround() && overVoid()) {
                // Over the void with nothing to fight: he flies back over solid ground instead of dropping.
                entityData.set(FLYING,true);setNoGravity(true);fallDistance=0;
                Vec3 to=lastSafe==null?Vec3.ZERO:lastSafe.subtract(position());
                setDeltaMovement(to.lengthSqr()<1?Vec3.ZERO:to.normalize().scale(Math.min(1.2,to.length()*.3)));
                return;
            }
            // Ground below: he comes down and lands.
            entityData.set(FLYING,false);setNoGravity(false);
            setDeltaMovement(getDeltaMovement().multiply(.5,1,.5));
            return;
        }
        if(!target.getUUID().equals(observedTarget)) {
            observedTarget=target.getUUID();brain=newBrain();sightAge=0;unseenTicks=0;meteoric.reset();
            lastSeen=target.position();lastSeenTick=Long.MIN_VALUE;
        }
        // a strong opponent keeps the released forms relentless; weak ones wear the armored form's patience
        boolean strongOpponent=BorosNpcCombat.strong(target);
        opponentTier=BorosNpcCombat.tier(target);
        if(!strongOpponent && ++weakCombatTicks>=irritationThreshold())irritated=true;
        // only a rival gets the released forms' relentless fight; lesser opponents are tested (BorosOpponentTier)
        brain.relentless(opponentTier==com.onepunchcrafts.runtime.combat.BorosOpponentTier.RIVAL);
        brain.restrained(opponentTier!=com.onepunchcrafts.runtime.combat.BorosOpponentTier.RIVAL);
        brain.irritated(irritated && !strongOpponent);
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
        long tick=level().getGameTime();
        Action current=action();
        // Torn apart, he does not wait to re-form where the blows land: he flees while regrowing.
        if(fleeAfterTear && current!=Action.CSRC && current!=Action.RELEASE && current!=Action.METEORIC_BURST) {
            fleeAfterTear=false;cancelAction();begin(Action.BACKSTEP,target);current=action();
        }
        // Standing in a barrage only burns the energy that regrows him: break contact.
        if(current!=Action.CSRC && current!=Action.RELEASE && current!=Action.METEORIC_BURST
                && current!=Action.BACKSTEP && current!=Action.SIDESTEP && barrage.escape(tick,getMaxHealth())) {
            cancelAction();begin(Action.BACKSTEP,target);
        }
        // While the barrage goes on, he stays out of its reach instead of charging back in: away when close,
        // blasts or circling from a distance.
        Action now=action();
        if(barrage.keepingAway(tick) && (now==Action.IDLE || now.melee() || now==Action.DASH || now==Action.INTERCEPT
                || now==Action.GRAB_DRIVE || now==Action.WATCH || now==Action.TAUNT || now==Action.GUARD)) {
            double gap=distanceTo(target);
            Action away=gap<com.onepunchcrafts.runtime.combat.BorosBarrageSense.SAFE_DISTANCE?(random.nextBoolean()?Action.SIDESTEP:Action.BACKSTEP)
                    :targetVisible && energy()>=BorosConfig.ENERGY_BLAST_COST?Action.ENERGY_BLAST:Action.ORBIT;
            cancelAction();begin(away,target);
        }
        // Meteoric Burst is his trump card, not a whim: against Saitama once his life (body and energy) is down to
        // the threshold; against anyone else, below it and losing the exchange (BorosMeteoricDecision).
        if(form()==1 && action()!=Action.METEORIC_BURST && action()!=Action.CSRC && action()!=Action.RELEASE
                && energy()>=100_000_000f && meteoric.wants(tick,com.onepunchcrafts.util.HelpUtility.isSaitamaServerSide(target),
                getHealth()+BorosRegeneration.reserve(energy()),target.getHealth())) {
            cancelAction();meteoricApproved=true;begin(Action.METEORIC_BURST,target);
        }
        // The cannon is his last resort: losing, and one more rebuild would leave him unable to fire it. Against
        // Saitama he holds nothing back, but in the manga's order: once Meteoric Burst has not been enough.
        boolean allOut=com.onepunchcrafts.util.HelpUtility.isSaitamaServerSide(target) && action()!=Action.CSRC && targetVisible
                && com.onepunchcrafts.runtime.combat.BorosUltimateDecision.allOut(form(),ultimateUsed,
                burstSince==Long.MIN_VALUE?0:tick-burstSince,energy(),BorosConfig.CSRC_MIN_ENERGY);
        if(allOut || form()>0 && !ultimateUsed && action()!=Action.CSRC && action()!=Action.BACKSTEP && barrage.quiet(tick) && targetVisible
                && ultimate.fire(tick,energy(),BorosConfig.CSRC_MIN_ENERGY,getMaxHealth())) {
            cancelAction();ultimateApproved=true;begin(Action.CSRC,target);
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
        if(casting())return;
        // A boss that cannot be carried is grabbed by clinging to it (latch) instead.
        if(action==Action.GRAB_DRIVE && !com.onepunchcrafts.compat.encounter.EncounterPlaybooks.carriable(target)) {
            nextLatch=0;action=distanceTo(target)>4?Action.DASH:Action.RUSH;
        }
        if(action==Action.METEORIC_BURST && energy()<100_000_000f){action=Action.JAB;}
        // Only the last-resort decision fires the cannon; the brain's own wish for it is overruled.
        if(action==Action.CSRC && !ultimateApproved)action=targetVisible && energy()>=BorosConfig.ENERGY_BLAST_COST?Action.ENERGY_BLAST:Action.INTERCEPT;
        ultimateApproved=false;
        // Likewise Meteoric Burst: only the decision above enters it.
        if(action==Action.METEORIC_BURST && !meteoricApproved)action=targetVisible && energy()>=BorosConfig.ENERGY_BLAST_COST?Action.ENERGY_BLAST:Action.INTERCEPT;
        meteoricApproved=false;
        float cost=switch(action){case ENERGY_BLAST->BorosConfig.ENERGY_BLAST_COST;
            case CHEST_BEAM->BorosConfig.ROARING_CANNON_COST;
            case REGENERATE->(float)BorosRegeneration.cost(getMaxHealth()*com.onepunchcrafts.runtime.combat.BorosNpcSurvival.REGEN_SHARE);
            default->0;};
        if(cost>energy() || level().getGameTime()<exhaustedUntil && cost>0)action=Action.DASH;
        else {
            energy(energy()-cost);
            if(action==Action.REGENERATE)ultimate.regrew(level().getGameTime(),cost);
        }
        decision++;setAction(action);brain.started(action);face(target,180);
        Vec3 prediction=target.getBoundingBox().getCenter().add(observedTargetVelocity.scale(3));
        lockedShotTarget=prediction;
        lockedAim=prediction.subtract(position().add(0,getBbHeight()*.60,0)).normalize();
        if(lockedAim.lengthSqr()<1e-6)lockedAim=getLookAngle();
        if(action==Action.REGENERATE)lastRegen=level().getGameTime();
        if(action==Action.CSRC) {
            if(form()!=2)setForm(2);
            float power=Mth.clamp(energy()/BorosNpcRules.ENERGY,.4f,1);
            energy(0);ultimateUsed=true;setDeltaMovement(Vec3.ZERO);
            long epoch=++castEpoch;
            BorosCollapsingStarCannon.castNpc((ServerLevel)level(),this,power,
                    ()->isAlive() && !isRemoved() && action()==Action.CSRC && castEpoch==epoch);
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
        int hold=BorosNpcRules.windupHold(action,form(),opponentTier);
        entityData.set(HOLD,hold);
        // The tell of a held blow: a low whoosh and sparks at his chest as he winds up.
        if(hold>0 && !level().isClientSide) {
            level().playSound(null,blockPosition(),SoundEvents.TRIDENT_RIPTIDE_1,SoundSource.HOSTILE,.5f,.6f);
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                    getX(),getY()+getBbHeight()*.65,getZ(),10,.35,.25,.35,.05);
        }
    }
    /** Once fired, the Collapsing Star Roaring Cannon runs to its end: only his death stops it. */
    private boolean casting(){return action()==Action.CSRC && isAlive() && !isRemoved();}
    private void finishCast() {
        if(action()!=Action.CSRC || actionAge(0)<brain.recoveryEnd(Action.CSRC,form()))return;
        setForm(1);exhaustedUntil=level().getGameTime()+BorosConfig.EXHAUSTED_COOLDOWN_TICKS;
        previous=Action.CSRC;setAction(Action.IDLE);
    }
    private void cancelAction() {
        if(casting())return;
        pendingContact=Action.IDLE;
        if(action()==Action.CSRC)level().broadcastEntityEvent(this,(byte)68);
        castEpoch++;previous=action();setAction(Action.IDLE);
    }
    private void setForm(int form) { setForm(form,true); }
    private void setForm(int form,boolean effects) {
        int before=form();
        entityData.set(FORM,Mth.clamp(form,0,2));
        if(form()!=2)burstSince=Long.MIN_VALUE;
        else if(before!=2)burstSince=level().getGameTime();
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
        // Nothing under him (an End island's edge): he flies rather than drop into the void.
        if(overVoid())flight=true;
        entityData.set(FLYING,flight);setNoGravity(flight);
        var intent=brain.steer(action,age,form(),new BorosNpcBrain.V(to.x,to.y,to.z),
                new BorosNpcBrain.V(observedTargetVelocity.x,observedTargetVelocity.y,observedTargetVelocity.z),flight);
        Vec3 desired=new Vec3(intent.x(),intent.y(),intent.z());
        double cap=BorosNpcRules.restrainedSpeed(opponentTier);
        if(target.onGround() && desired.length()>cap)desired=desired.normalize().scale(cap);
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
                BorosNpcCombat.hit(this,carried,"drive_impact",com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_DRIVE_PUNCH,false);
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
                && com.onepunchcrafts.compat.encounter.EncounterPlaybooks.carriable(target)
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
            BorosNpcCombat.hit(this,target,"grab",com.onepunchcrafts.runtime.combat.BorosDamageRules.NPC_GRAB,false);carryImpact(true);recordExchange(true);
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
            if(toward.dot(getLookAngle())>.25)amount*=(float)com.onepunchcrafts.runtime.combat.BorosDamageRules.GUARD_TAKEN;
        }
        boolean projected=source.getEntity() instanceof LivingEntity attacker && MinecraftDamageAdapter.activeStrike(attacker,this)!=null;
        // Only Serious blows (and commands or the void) pass whole, however big a blow is: a boss's
        // "infinite" attack is still capped like any other.
        if(!projected && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
            amount=(float)Math.min(amount*com.onepunchcrafts.runtime.combat.BorosDamageRules.taken(form()),BorosMitigationInterceptor.MAX_DAMAGE_PER_HIT);
        float healthBefore=getHealth();
        BorosRegeneration.Blow blow=definitive(source)?null:BorosRegeneration.absorb(amount,healthBefore,energy());
        float landed=amount;
        if(blow!=null)amount=blow.damage();
        boolean accepted=super.hurt(source,amount);
        if(accepted && source.getEntity()!=null)barrage.hit(level().getGameTime(),landed);
        if(accepted && source.getEntity()!=null)meteoric.taken(level().getGameTime(),landed);
        if(accepted && blow!=null && (blow.tornApart() || blow.dies())) {
            energy((float)(energy()-blow.energyCost()));ultimate.regrew(level().getGameTime(),blow.energyCost());
        }
        if(accepted && blow!=null && blow.tornApart() && rebuildTicks==0) {
            cancelAction();rebuildTicks=BorosRegeneration.REBUILD_TICKS;fleeAfterTear=true;
            entityData.set(TORN_AT,level().getGameTime());
            var server=(ServerLevel)level();
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION,getX(),getY()+getBbHeight()*.5,getZ(),4,.6,.9,.6,0);
            // The body bursts: blood and flesh thrown outward with the pieces.
            server.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.55f,.03f,.08f),2.4f),
                    getX(),getY()+getBbHeight()*.55,getZ(),70,.9,1.1,.9,.6);
            float[] skin=form()==2?new float[]{.95f,.55f,.75f}:new float[]{.12f,.2f,.5f};
            server.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(skin[0],skin[1],skin[2]),2f),
                    getX(),getY()+getBbHeight()*.55,getZ(),40,1,1.1,1,.6);
            level().playSound(null,blockPosition(),SoundEvents.BEACON_POWER_SELECT,SoundSource.HOSTILE,1.4f,.6f);
        }
        if(accepted) {
            brain.hurt();lastDamage=level().getGameTime();
            if(form()==0)armorDamage=Math.max(armorDamage,getMaxHealth()-getHealth());
            // Hit by someone: he turns on them only if they outrank his current opponent; the small fry are ignored.
            if(source.getEntity() instanceof LivingEntity attacker && BorosNpcCombat.opponent(this,attacker) && attacker!=getTarget() && !ignored(attacker)
                    && (getTarget()==null || !getTarget().isAlive() || com.onepunchcrafts.runtime.combat.BorosRivalry.prefer(
                    BorosNpcCombat.power(attacker),BorosNpcCombat.power(getTarget()))))setTarget(attacker);
            if(carried!=null && source.getEntity()==carried && grappleEscape.hit(level().getGameTime(),
                    Math.max(0,healthBefore-getHealth()),getMaxHealth()))cancelAction();
            if(isAlive() && raw>getMaxHealth()*.025f && action()==Action.REGENERATE)cancelAction();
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
        if(decoy!=null){decoy.discard();decoy=null;}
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
        tag.putBoolean("BorosUltimateUsed",ultimateUsed);tag.putInt("BorosRebuild",rebuildTicks);
        tag.putInt("BorosWeakCombat",weakCombatTicks);tag.putBoolean("BorosIrritated",irritated);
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
        rebuildTicks=Mth.clamp(tag.getInt("BorosRebuild"),0,BorosRegeneration.REBUILD_TICKS);
        weakCombatTicks=Math.max(0,tag.getInt("BorosWeakCombat"));irritated=tag.getBoolean("BorosIrritated");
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
