package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Situation;

/**
 * Armored Boros invites attacks, punishes commitment and briefly tests the opponent. Worn out by weak
 * opponents for minutes, he loses patience: irritated, he stops testing and laughing and hunts them
 * down with dashes, rushes, full strings and volleys.
 */
public final class BorosNpcArmoredBrain {
    private boolean irritated;
    public void irritated(boolean value){irritated=value;}
    private boolean lenient;
    private int openings;
    /** Testing a lesser opponent: he answers only every other opening with a counter. */
    public void lenient(boolean value){lenient=value;}
    public record Choice(Action action,boolean counter) {}
    private int barrage,nextScare=160,retreatAttempts,orbitSegments;
    private boolean tauntPending;
    private final java.util.Random random;
    public BorosNpcArmoredBrain(long seed){random=new java.util.Random(seed);}
    private int lastDefense=-1000,nextPressure=100,pressureUntil,lastTaunt=-1000,variation;
    private boolean pressing,counterReady,counterFollowUp,landed,newHurt;
    private Action lastHit=Action.IDLE;
    public void hurt(){newHurt=true;}
    public void hit(Action action,boolean connected){lastHit=action;landed=connected;}
    public Action react(Situation s,boolean projectile) {
        if(!s.visible() || s.combatTicks()-lastDefense<14)return Action.IDLE;
        if(!(projectile || s.distance()<5.5 && (s.targetAttacking() || newHurt)))return Action.IDLE;
        lastDefense=s.combatTicks();newHurt=false;counterReady=!lenient || (++openings&1)==0;counterFollowUp=false;
        return (++variation%3)==0 && s.distance()<4.5?Action.GUARD:Action.SIDESTEP;
    }
    private Choice laughFromDistance(Situation s) {
        if(BorosNpcRules.canTaunt(s.distance())) {
            tauntPending=false;retreatAttempts=0;lastTaunt=s.combatTicks();return new Choice(Action.TAUNT,false);
        }
        if(++retreatAttempts>2){tauntPending=false;retreatAttempts=0;return new Choice(Action.ORBIT,false);}
        return new Choice(Action.STANDOFF,false);
    }
    /** No more patience: always closing in, striking in full strings, or firing volleys from range. */
    private Choice furious(Situation s) {
        if(barrage>0){barrage--;return new Choice(Action.ENERGY_BLAST,false);}
        if(s.distance()>10) {
            if(random.nextFloat()<.4f){barrage=2;return new Choice(Action.ENERGY_BLAST,false);}
            return new Choice(Action.DASH,false);
        }
        if(s.distance()>4)return new Choice(random.nextFloat()<.5f?Action.RUSH:Action.DASH,false);
        if(landed && lastHit==Action.JAB){landed=false;return new Choice(Action.CROSS,false);}
        if(landed && lastHit==Action.CROSS){landed=false;return new Choice(Action.KICK,false);}
        if(landed && lastHit==Action.KICK){landed=false;return new Choice(Action.RUSH,false);}
        return new Choice(random.nextFloat()<.4f?Action.RUSH:Action.JAB,false);
    }
    public Choice decide(Situation s,int blocked,boolean projectile) {
        if(BorosNpcRules.releaseArmor(s.healthShare(),1))return new Choice(Action.RELEASE,false);
        if(!s.visible())return new Choice(Action.ORBIT,false);
        if(blocked>=6)return new Choice(s.previous()==Action.ORBIT?Action.DASH:Action.ORBIT,false);
        Action reaction=react(s,projectile);
        if(reaction!=Action.IDLE)return new Choice(reaction,false);
        if(irritated)return furious(s);
        if(s.previous()==Action.TAUNT)return new Choice(Action.WATCH,false);
        if(barrage>0){barrage--;return new Choice(Action.ENERGY_BLAST,false);}
        if(s.combatTicks()>=nextScare) {
            nextScare=s.combatTicks()+100+random.nextInt(101);
            if(random.nextFloat()<.65f) {
                int scare=random.nextInt(3);
                if(scare==0){barrage=3;return new Choice(Action.ENERGY_BLAST,false);}
                if(scare==1 && s.distance()<10)return new Choice(Action.GRAB_DRIVE,false);
                pressing=true;pressureUntil=s.combatTicks()+48;return new Choice(Action.DASH,false);
            }
        }
        if(counterReady) {
            counterReady=false;
            if(s.distance()<8.5){counterFollowUp=true;landed=false;return new Choice(Action.RUSH,true);}
            return new Choice(Action.WATCH,false);
        }
        if(counterFollowUp && s.previous()==Action.RUSH) {
            counterFollowUp=false;
            if(landed && lastHit==Action.RUSH && s.distance()<5){landed=false;return new Choice(Action.KICK,true);}
            return new Choice(Action.ORBIT,false);
        }
        if(tauntPending)return laughFromDistance(s);
        if(pressing && s.combatTicks()>=pressureUntil) {
            pressing=false;landed=false;tauntPending=true;retreatAttempts=0;
            return laughFromDistance(s);
        }
        if(!pressing && s.combatTicks()>=nextPressure) {
            pressing=true;pressureUntil=s.combatTicks()+54;
            nextPressure=s.combatTicks()+120+Math.floorMod(s.variant()*31,41);
        }
        if(pressing) {
            if(s.distance()>4)return new Choice(Action.DASH,false);
            if(landed && lastHit==Action.JAB){landed=false;return new Choice(Action.CROSS,false);}
            return new Choice(Action.RUSH,false);
        }
        if(s.previous().melee()) {
            if(s.combatTicks()-lastTaunt>100){tauntPending=true;retreatAttempts=0;return laughFromDistance(s);}
            return new Choice(Action.BACKSTEP,false);
        }
        if(s.previous()==Action.WATCH && s.distance()>18)return new Choice(Action.DASH,false);
        if(s.previous()==Action.WATCH){orbitSegments=2+random.nextInt(3);return new Choice(Action.ORBIT,false);}
        if(s.previous()==Action.ORBIT && --orbitSegments>0)return new Choice(Action.ORBIT,false);
        return new Choice(Action.WATCH,false);
    }
}
