package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Situation;

/** Stateful encounter decisions and steering, shared verbatim with the headless arena. */
public final class BorosNpcBrain {
    public record V(double x,double y,double z) {
        public V add(V b){return new V(x+b.x,y+b.y,z+b.z);}
        public V mul(double a){return new V(x*a,y*a,z*a);}
        public double length(){return Math.sqrt(x*x+y*y+z*z);}
        public V unit(){double l=length();return l<1e-6?new V(0,0,0):mul(1/l);}
    }
    private final BorosNpcArmoredBrain armored;
    private final BorosNpcSequence sequence=new BorosNpcSequence();
    private final BorosNpcSurvival survival=new BorosNpcSurvival();
    private boolean observedSwing;
    private int openingUntil=-1;
    private int blockedTicks,misses,streak,pressure,side=1,decisions,hiddenDecisions;
    private boolean connected, counter,projectileThreat,targetAirborne;
    private int confirmedStrikes;
    private long lastKnee=-1000;
    private Action lastConnected=Action.IDLE;
    private Action resolvedAction=Action.IDLE;
    private boolean resolvedHit;
    private long lastDefense=-1000,lastRanged=-1000,lastCannon=-1000;
    private double targetSpeed,altitudeGap,retreatSpeed;
    private int chaseTicks,kitePressure,releasedVolley,punishShots,punishChaseActions;
    private boolean punishApproach;
    private long punishReady=-1000;
    private final boolean earlyUltimate;
    private int motionTicks;
    private final double orbitPhase;
    public BorosNpcBrain(){this(0);}
    /**
     * Facing a strong opponent, Released and Meteoric Boros never stand idle: no rooted regeneration,
     * no planted guard; every decision fires, closes in, strikes or moves (passive regeneration goes on).
     */
    private boolean relentless;
    public void relentless(boolean strongOpponent){relentless=strongOpponent;}
    /**
     * Facing an opponent he is only testing (BorosOpponentTier below RIVAL): a landed blow no longer flows straight
     * into the next one, and the armored form counters only every other opening.
     */
    private boolean restrained;
    public void restrained(boolean lesserOpponent){restrained=lesserOpponent;armored.lenient(lesserOpponent);}
    /** Armored Boros worn out by weak opponents: see BorosNpcArmoredBrain#irritated. */
    public void irritated(boolean irritated){armored.irritated(irritated);}
    public BorosNpcBrain(long seed){armored=new BorosNpcArmoredBrain(seed);orbitPhase=(mix(seed)>>>1)%1000*.01;earlyUltimate=(mix(seed)&1)==0;}
    private static long mix(long v){
        v=(v^(v>>>30))*0xbf58476d1ce4e5b9L;
        v=(v^(v>>>27))*0x94d049bb133111ebL;return v^(v>>>31);
    }
    public boolean wantsUltimate(Situation s){
        return s.form()>0 && !s.usedUltimate() && s.visible() && s.healthShare()>0
                && (s.healthShare()<=.03 || s.healthShare()<.10 && earlyUltimate);
    }
    public void observeOpponent(V to,V velocity){
        motionTicks++;
        targetSpeed=velocity.length();altitudeGap=to.y;
        retreatSpeed=velocity.x*to.unit().x+velocity.y*to.unit().y+velocity.z*to.unit().z;
        if(to.length()>4 && retreatSpeed>.35){chaseTicks++;kitePressure=Math.min(100,kitePressure+2);}
        else {chaseTicks=Math.max(0,chaseTicks-1);kitePressure=Math.max(0,kitePressure-1);}
    }
    public void observeSwing(boolean swinging,boolean visible,double distance,int tick) {
        if(!visible){observedSwing=false;openingUntil=-1;return;}
        if(observedSwing && !swinging && distance<=7.5)openingUntil=tick+8;
        observedSwing=swinging;
    }
    public void started(Action action) {
        resolvedAction=action;resolvedHit=false;
        sequence.started(action);
        if(action==Action.RELEASE || action==Action.METEORIC_BURST || action==Action.CSRC)sequence.clear();
    }
    public void observeAirborne(boolean airborne){targetAirborne=airborne;}
    public int blockedTicks(){return blockedTicks;}
    public void observeMotion(double wanted,double actual){
        blockedTicks=wanted>.15 && actual<wanted*.15?Math.min(80,blockedTicks+1):Math.max(0,blockedTicks-2);
    }
    public void hit(Action action,boolean hit){
        armored.hit(action,hit);
        resolvedHit=(action==Action.RUSH || action==Action.CHEST_BEAM) && resolvedAction==action?(resolvedHit || hit):hit;resolvedAction=action;
        sequence.contact(action,hit);
        connected=hit;
        if(hit){lastConnected=action;streak++;misses=0;if(action.melee())confirmedStrikes=Math.min(8,confirmedStrikes+1);
            if(action==Action.AERIAL_KNEE)confirmedStrikes=0;}
        else {streak=0;misses++;kitePressure=Math.min(100,kitePressure+15);}
    }
    public void hurt(){openingUntil=-1;armored.hurt();pressure=Math.min(6,pressure+2);}
    public boolean counter(){return counter;}
    public int recoveryEnd(Action action,int form) {
        if(action==Action.ENERGY_BLAST)return form==2?4:6;
        if(action==Action.REGENERATE)return BorosNpcSurvival.REGEN_TICKS;
        // Confirmed strikes can flow into the next action once the authored recoil ends.
        // Whiffs retain full recovery, and rush keeps every authored contact.
        return !restrained && action.melee() && action!=Action.RUSH && resolvedAction==action && resolvedHit
                ?action.contact+2:action.duration;
    }
    private int lastGrab=-1000;
    public Action armoredReaction(Situation s) {
        return s.form()==0 && !BorosNpcRules.releaseArmor(s.healthShare(),1)?armored.react(s,projectileThreat):Action.IDLE;
    }
    public void observeProjectile(boolean incoming){projectileThreat=incoming;}
    public Action survivalReaction(Situation s,Action current) {
        Action choice=survival.react(s,current,projectileThreat);
        if(choice!=Action.IDLE){sequence.clear();connected=false;}
        return choice;
    }
    public Action decide(Situation s){
        decisions++;counter=false;
        hiddenDecisions=s.visible()?0:Math.min(8,hiddenDecisions+1);
        if(decisions%3==0)pressure=Math.max(0,pressure-1);
        if(wantsUltimate(s))return Action.CSRC;
        if(s.form()==0 && BorosNpcRules.releaseArmor(s.healthShare(),1))return Action.RELEASE;
        Action recovery=survival.choose(s,projectileThreat || blockedTicks>=6);
        if(relentless && s.form()>0 && recovery==Action.REGENERATE)
            recovery=s.visible() && s.energy()>=4_000_000f && s.distance()>6?Action.ENERGY_BLAST:Action.INTERCEPT;
        if(recovery!=Action.IDLE){sequence.clear();connected=false;return recovery;}
        if(s.form()==1 && s.energy()>=100_000_000f && (s.healthShare()<.58 || chaseTicks>=100 || s.combatTicks()>=480 && s.exchanges()>=8))return Action.METEORIC_BURST;
        // Occlusion changes pursuit, not ownership of the encounter.
        if(!s.visible()){sequence.clear();connected=false;return blockedTicks>=6?Action.ORBIT:Action.DASH;}
        Action chain=sequence.next(s,targetAirborne,blockedTicks);
        if(chain!=Action.IDLE){counter=sequence.counter();return chain;}
        Action punishment=punishEvasion(s);
        if(punishment!=Action.IDLE)return punishment;
        if(s.form()==0) {
            if(blockedTicks>=6 && s.previous()!=Action.ORBIT)side=-side;
            var choice=armored.decide(s,blockedTicks,projectileThreat);counter=choice.counter();return choice.action();
        }
        if(projectileThreat && s.combatTicks()-lastDefense>35) {
            lastDefense=s.combatTicks();side=-side;connected=false;return Action.BACKSTEP;
        }
        if(blockedTicks>=6 || !s.visible()) {
            if(blockedTicks>=6 && s.previous()!=Action.ORBIT)side=-side;
            connected=false;
            return Action.ORBIT;
        }
        // Punish a visible completed swing while the opponent is still within reach.
        if(openingUntil>=s.combatTicks() && !s.targetAttacking() && s.distance()<=6.5) {
            openingUntil=-1;counter=true;connected=false;
            return s.distance()>3.5?Action.RUSH:Action.CROSS;
        }
        // Follow actual contact and observed launch before resuming ranged patterns.
        if(connected && s.form()>0 && s.distance()>3.4 && s.distance()<64
                && (lastConnected==Action.CROSS || lastConnected==Action.KICK || lastConnected==Action.RUSH || lastConnected==Action.AERIAL_KNEE || lastConnected==Action.GRAB_DRIVE)) {
            connected=false;return Action.INTERCEPT;
        }
        if(s.form()==2 && targetAirborne && confirmedStrikes>=3 && s.distance()<11
                && s.combatTicks()-lastKnee>=100) {
            lastKnee=s.combatTicks();return Action.AERIAL_KNEE;
        }
        if(s.form()>0 && connected && confirmedStrikes>=2 && s.distance()<4.2
                && s.combatTicks()-lastGrab>=180) {
            lastGrab=s.combatTicks();connected=false;return Action.GRAB_DRIVE;
        }
        if(!relentless && s.previous()==Action.BACKSTEP && !s.regenerated() && s.healthShare()<.45
                && s.energy()>=150_000_000f && s.recentlyHurt() && s.distance()>=9)return Action.REGENERATE;
        if(s.form()==0 || s.distance()<6)releasedVolley=0;
        if(s.form()>0 && s.distance()>=6 && s.distance()<96 && s.energy()>=4_000_000f) {
            // Keep firing while changing angle; finish each volley with a real approach.
            if(releasedVolley<(s.form()==2?5:3)) {
                releasedVolley++;lastRanged=s.combatTicks();return Action.ENERGY_BLAST;
            }
            if(s.form()==1 && releasedVolley==3 && s.distance()>=14 && s.energy()>=160_000_000f
                    && s.combatTicks()-lastCannon>=80) {
                releasedVolley++;lastCannon=s.combatTicks();lastRanged=s.combatTicks();
                return Action.CHEST_BEAM;
            }
            releasedVolley=0;side=-side;connected=false;
            sequence.start(s.combatTicks());
            return sequence.next(s,targetAirborne,blockedTicks);
        }
        // A retreating opponent calls for pressure, not another slow contact attempt.
        boolean escaping=retreatSpeed>.35 || kitePressure>=15 || misses>0;
        if(s.form()>0 && escaping && s.distance()<16 && s.previous()==Action.ENERGY_BLAST)
            return Action.RUSH;
        if(s.form()>0 && s.energy()>=4_000_000f && s.distance()>4 && s.distance()<96
                && s.combatTicks()-lastRanged>=12 && escaping && s.previous()!=Action.ENERGY_BLAST) {
            lastRanged=s.combatTicks();return Action.ENERGY_BLAST;
        }
        // Secure altitude before committing to a stationary cannon, keeping mobile blasts available.
        if(Math.abs(altitudeGap)>3 && s.distance()>4)return Action.DASH;
        // Never heal while standing in the opponent's attack range.
        if(!relentless && s.form()>0 && !s.regenerated() && s.healthShare()<.45 && s.energy()>=150_000_000f
                && s.recentlyHurt())return s.distance()<9?Action.BACKSTEP:Action.REGENERATE;
        if(s.previous()==Action.GUARD && s.distance()<4.2){counter=true;return Action.CROSS;}
        if(s.targetAttacking() && s.distance()<5 && s.combatTicks()-lastDefense>45 && pressure>0) {
            lastDefense=s.combatTicks();connected=false;
            // against a strong opponent, a released Boros slips aside instead of planting a guard
            if(relentless && s.form()>0)return pressure>=4?Action.BACKSTEP:Action.SIDESTEP;
            return pressure>=4?Action.BACKSTEP:Action.GUARD;
        }
        if(s.form()>0 && s.visible() && s.distance()>5 && s.distance()<96 && s.energy()>=4_000_000f) {
            if(s.distance()>12 && s.energy()>=160_000_000f && s.combatTicks()-lastCannon>=100
                    && s.combatTicks()-lastRanged>=24 && s.previous()!=Action.CHEST_BEAM) {
                lastCannon=s.combatTicks();lastRanged=s.combatTicks();return Action.CHEST_BEAM;
            }
            if(s.combatTicks()-lastRanged>=32 && s.previous()!=Action.ENERGY_BLAST) {
                lastRanged=s.combatTicks();return Action.ENERGY_BLAST;
            }
        }
        if(s.distance()>11)return Action.DASH;
        if(s.distance()>3.5) return s.form()>0 && s.distance()<9 && (targetSpeed>.4 || pressure>=3)
                && s.previous()!=Action.RUSH?Action.RUSH:Action.DASH;
        if(misses>=2 || streak>=6){side=-side;misses=0;streak=0;connected=false;return Action.ORBIT;}
        if(connected){
            connected=false;
            if(lastConnected==Action.CROSS && s.form()>0 && s.energy()>=4_000_000f
                    && s.combatTicks()-lastRanged>=24) {
                lastRanged=s.combatTicks();return Action.ENERGY_BLAST;
            }
            return switch(lastConnected){case JAB->Action.CROSS;case CROSS->Action.KICK;default->Action.JAB;};
        }
        if(s.previous()==Action.ORBIT || s.previous()==Action.BACKSTEP)return Action.JAB;
        // Stable seeded variation rather than a repeating modulo attack list.
        int noise=Integer.rotateLeft(s.variant()*0x45d9f3b,13)^decisions*0x27d4eb2d;
        return (noise&7)==0 && s.form()>0?Action.RUSH:(noise&3)==0?Action.CROSS:Action.JAB;
    }
    /** Punish repeated failed contacts and observed retreat, using only current visible information. */
    private Action punishEvasion(Situation s) {
        if(!s.visible() || blockedTicks>=6) {punishShots=0;punishApproach=false;punishChaseActions=0;return Action.IDLE;}
        if(punishShots>0 && (s.energy()<4_000_000f || s.distance()>=76)) {
            punishShots=0;punishApproach=false;return Action.DASH;
        }
        if(punishShots>0 && s.distance()<2.8) {
            punishShots=0;punishApproach=false;return Action.RUSH;
        }
        if(punishChaseActions>0) {
            punishChaseActions--;
            if(s.distance()<9){punishChaseActions=0;return Action.RUSH;}
            return Action.DASH;
        }
        if(punishShots==0 && !punishApproach && s.combatTicks()>=punishReady
                && s.distance()>=2.8 && s.distance()<76 && s.energy()>=4_000_000f
                && (misses>=2 || chaseTicks>=16 || kitePressure>=30)) {
            punishShots=6;punishReady=s.combatTicks()+70;
            misses=0;kitePressure=0;chaseTicks=0;releasedVolley=0;connected=false;side=-side;
        }
        if(punishShots>0) {
            punishShots--;punishApproach=punishShots==0;lastRanged=s.combatTicks();return Action.ENERGY_BLAST;
        }
        if(punishApproach) {
            punishApproach=false;connected=false;
            if(s.form()>0) {
                sequence.start(s.combatTicks());
                return sequence.next(s,targetAirborne,blockedTicks);
            }
            if(s.distance()<9)return Action.RUSH;
            punishChaseActions=2;return Action.DASH;
        }
        return Action.IDLE;
    }
    public double armoredAltitude(Action action) {
        return action==Action.ORBIT?2+3*Math.sin(motionTicks*.055+orbitPhase):0;
    }
    public V steer(Action action,int age,int form,V to,V targetVelocity,boolean flying){
        targetSpeed=targetVelocity.length();altitudeGap=to.y;
        double distance=to.length(),horizontal=Math.hypot(to.x,to.z);
        V radial=horizontal<1e-5?new V(0,0,1):new V(to.x/horizontal,0,to.z/horizontal);
        boolean armoredOrbit=form==0 && (action==Action.ORBIT || action==Action.WATCH);
        int orbitDirection=Math.sin(motionTicks*.047+orbitPhase)+.35*Math.sin(motionTicks*.019+orbitPhase)>0?1:-1;
        V tangent=new V(-radial.z,0,radial.x).mul(armoredOrbit?side*orbitDirection:side);
        double speed=form==2?8.5:form==1?3.2:1.8;
        V desired=new V(0,0,0);
        if(action==Action.WATCH) {
            return new V(0,0,0);
        } else if(action==Action.STANDOFF) {
            double radialSpeed=clamp((horizontal-12)*.7,-3.2,2.8);
            desired=radial.mul(radialSpeed).add(tangent.mul(horizontal<10?.35:0));
        } else if(action==Action.SIDESTEP) {
            if(survival.active())desired=age<4?tangent.mul(4).add(radial.mul(-2))
                    :radial.mul(-Math.min(3,Math.max(0,16-distance))).add(tangent.mul(.7));
            else desired=age<4?tangent.mul(3.8).add(radial.mul(-.15))
                    :radial.mul(clamp((horizontal-2.7)*.4,-.25,.8));
        } else if(action==Action.ORBIT) {
            double spacing=blockedTicks>5?7:form==0?7+4*Math.sin(motionTicks*.041+orbitPhase):4.5;
            desired=tangent.mul((form==0?1.7:Math.min(1.3,speed*.65))).add(radial.mul(clamp((horizontal-spacing)*.3,-.95,1.4)));
            if(flying)desired=desired.add(new V(0,clamp((to.y+Math.min(6,hiddenDecisions*1.5))*.3
                    +(blockedTicks>5?.7:.15),-.7,.9),0));
        } else if(action==Action.BACKSTEP) {
            if(survival.active()) {
                double retreat=Math.min(form==2?5:3.2,Math.max(0,distance<18?18-distance:0));
                if(age<12)desired=radial.mul(-retreat).add(tangent.mul(retreat*.4));
            } else if(age<8)desired=radial.mul(-speed*1.4).add(tangent.mul(speed*.35));
            if(flying)desired=desired.add(new V(0,.25,0));
        } else if(action==Action.DASH || action==Action.INTERCEPT || action==Action.GRAB_DRIVE || action==Action.RUSH && age<3) {
            // Predict only observed momentum, with bounded lead and braking before contact.
            V lead=action==Action.INTERCEPT && sequence.active()
                    ?sequence.approach(to,targetVelocity,age,side,form==2?16:8)
                    :intercept(to,targetVelocity,form==2?16:form==1?8:9);
            V aim=to.add(lead);
            double burst=form==2?16:form==1?8:9;
            double spacing=hiddenDecisions>0?.6:2.3;
            desired=aim.unit().mul(Math.min(burst,Math.max(0,distance-spacing)));
        } else if(action.melee()) {
            // Hold the contact window, approach during preparation, recover on a lateral line.
            double lunge=action==Action.RUSH?(form==2?14:form==1?8.5:7):form==2?10:form==1?5.5:2.8;
            boolean contactWindow=action==Action.RUSH?age<=18:age<=action.contact;
            double approach=Math.min(contactWindow?lunge:speed,Math.max(0,distance-2.1));
            V aim=to.add(intercept(to,targetVelocity,lunge));
            desired=aim.unit().mul(approach);
            if(age>action.contact+3 && action!=Action.RUSH)desired=desired.add(tangent.mul(.16));
        } else if(action==Action.ENERGY_BLAST) {
            double castingSpeed=form==2?12:form==1?6.4:2.8;
            V aim=to.add(intercept(to,targetVelocity,castingSpeed));
            double lateral=form==2?3.2:form==1?1.8:.65;
            double spacing=form==1?8:5;
            desired=tangent.mul(lateral).add(aim.unit().mul(Math.min(castingSpeed,Math.max(0,distance-spacing))));
        } else if(action==Action.IDLE) {
            desired=tangent.mul(.3).add(radial.mul(clamp((horizontal-9)*.12,-.4,.4)));
        }
        if(action.rooted() || action==Action.REGENERATE || action==Action.GUARD)return new V(0,0,0);
        if(hiddenDecisions==0 && distance<2.1 && (action.melee() || action==Action.DASH || action==Action.INTERCEPT))
            desired=to.unit().mul(-Math.min(.8,(2.1-distance)*.8));
        // Altitude control is continuous across approach, strafing and blast recovery.
        // Otherwise horizontal-only actions leave the boss hovering at the ground.
        if(flying && !(action==Action.ORBIT && hiddenDecisions>0)) {
            double climb=form==2?6:form==1?2.1:1.15;
            desired=new V(desired.x,clamp((to.y+(form==0?armoredAltitude(action):0))*.55+targetVelocity.y*.8,-climb,climb),desired.z);
        }
        return flying?desired:new V(desired.x,0,desired.z);
    }
    /** Bounded interception of observed velocity; no teleport or access to opponent input. */
    public static V intercept(V to,V velocity,double speed){
        double a=velocity.x*velocity.x+velocity.y*velocity.y+velocity.z*velocity.z-speed*speed;
        double b=2*(to.x*velocity.x+to.y*velocity.y+to.z*velocity.z),c=to.length()*to.length();
        double t=to.length()/Math.max(.1,speed);
        double d=b*b-4*a*c;
        if(Math.abs(a)>.0001 && d>=0){
            double x=(-b-Math.sqrt(d))/(2*a),y=(-b+Math.sqrt(d))/(2*a);
            if(x>0 || y>0)t=x>0 && y>0?Math.min(x,y):Math.max(x,y);
        }
        V lead=velocity.mul(clamp(t,0,6));double max=18;
        return lead.length()>max?lead.unit().mul(max):lead;
    }
    public static double clamp(double v,double lo,double hi){return Math.max(lo,Math.min(hi,v));}
}
