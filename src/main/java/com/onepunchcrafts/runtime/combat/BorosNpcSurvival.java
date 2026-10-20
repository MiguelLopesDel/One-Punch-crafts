package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Situation;

/** Finite retreat, recovery and re-entry; shares the normal energy/cooldown rules. */
public final class BorosNpcSurvival {
    public static final int REGEN_TICKS=32;
    public static final double REGEN_SHARE=.30;
    private boolean active;
    private int readyAt,retreatUntil;
    public boolean active(){return active;}
    private Action start(Situation s){active=true;retreatUntil=s.combatTicks()+48;readyAt=s.combatTicks()+140;return s.distance()<4 && s.targetAttacking()?Action.SIDESTEP:Action.BACKSTEP;}
    public Action react(Situation s,Action current,boolean projectile) {
        if(s.form()==0 || current==Action.CSRC || current==Action.RELEASE || current==Action.METEORIC_BURST)return Action.IDLE;
        if(current==Action.REGENERATE && (s.distance()<7 && s.targetAttacking() || projectile)) {
            active=true;retreatUntil=s.combatTicks()+32;return Action.SIDESTEP;
        }
        if(active || s.combatTicks()<readyAt || s.healthShare()>.35 || !s.recentlyHurt()
                || current==Action.BACKSTEP || current==Action.SIDESTEP || current==Action.GUARD)return Action.IDLE;
        return start(s);
    }
    public Action choose(Situation s,boolean projectile) {
        if(s.form()==0)return Action.IDLE;
        if(!active) {
            if(s.combatTicks()<readyAt || s.healthShare()>.35 || !s.recentlyHurt())return Action.IDLE;
            return start(s);
        }
        if(s.previous()==Action.REGENERATE) {
            active=false;readyAt=s.combatTicks()+160;return s.visible()?Action.INTERCEPT:Action.DASH;
        }
        if(!projectile && !s.regenerated() && s.energy()>=150_000_000f && (s.distance()>=10 || !s.visible() && s.distance()>=6))return Action.REGENERATE;
        if(s.combatTicks()<retreatUntil)return projectile || s.distance()<4 && s.previous()==Action.BACKSTEP?Action.SIDESTEP:Action.BACKSTEP;
        active=false;readyAt=s.combatTicks()+100;
        return s.visible() && s.distance()>6 && s.energy()>=4_000_000f?Action.ENERGY_BLAST:Action.INTERCEPT;
    }
}
