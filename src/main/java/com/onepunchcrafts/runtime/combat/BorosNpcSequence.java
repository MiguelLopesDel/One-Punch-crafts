package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.runtime.combat.BorosNpcRules.Action;
import com.onepunchcrafts.runtime.combat.BorosNpcRules.Situation;

/** Short, bounded choreography driven by actual contact; no scoring or opponent learning. */
public final class BorosNpcSequence {
    private enum Step { NONE, APPROACH, CLOSE, AFTER_RUSH, FOLLOW_CONTACT, AFTER_CROSS, FINISH_CONTACT, AFTER_EVADE }
    private Step step=Step.NONE;
    private Action expected=Action.IDLE;
    private boolean confirmed,counter;
    private int approaches;
    private long expires;

    public void start(int tick) { clear();step=Step.APPROACH;expires=tick+100; }
    public void clear() { step=Step.NONE;expected=Action.IDLE;confirmed=false;counter=false;approaches=0; }
    public boolean active() { return step!=Step.NONE; }
    public boolean counter() { return counter; }
    public void started(Action actual) { if(active() && actual!=expected)clear(); }
    public void contact(Action action,boolean hit) { if(action==expected)confirmed|=hit; }

    private Action issue(Action action,Step next) {
        expected=action;step=next;confirmed=false;return action;
    }
    public Action next(Situation s,boolean airborne,int blockedTicks) {
        counter=false;
        if(!active())return Action.IDLE;
        if(s.form()==0 || !s.visible() || blockedTicks>=6 || s.combatTicks()>expires
                || s.distance()>76 || s.previous()!=expected && expected!=Action.IDLE) {
            clear();return Action.IDLE;
        }
        return switch(step) {
            case APPROACH -> { approaches++;yield issue(Action.INTERCEPT,Step.CLOSE); }
            case CLOSE -> {
                if(s.distance()<=9)yield issue(Action.RUSH,Step.AFTER_RUSH);
                if(approaches++<2)yield issue(Action.INTERCEPT,Step.CLOSE);
                clear();yield Action.IDLE;
            }
            case AFTER_RUSH -> {
                if(!confirmed)yield issue(Action.SIDESTEP,Step.AFTER_EVADE);
                if(s.distance()<=4.5)yield issue(Action.CROSS,Step.AFTER_CROSS);
                if(s.distance()<=36)yield issue(Action.INTERCEPT,Step.FOLLOW_CONTACT);
                clear();yield Action.IDLE;
            }
            case FOLLOW_CONTACT -> {
                if(s.distance()<=5)yield issue(Action.CROSS,Step.AFTER_CROSS);
                clear();yield Action.IDLE;
            }
            case AFTER_CROSS -> {
                if(!confirmed)yield issue(Action.SIDESTEP,Step.AFTER_EVADE);
                if(s.distance()<=5) {
                    Action finish=s.form()==2 && airborne?Action.AERIAL_KNEE:Action.KICK;
                    clear();yield finish;
                }
                if(s.distance()<=36)yield issue(Action.INTERCEPT,Step.FINISH_CONTACT);
                clear();yield Action.IDLE;
            }
            case FINISH_CONTACT -> {
                Action finish=s.distance()<=6?(s.form()==2 && airborne?Action.AERIAL_KNEE:Action.KICK):Action.IDLE;
                clear();yield finish;
            }
            case AFTER_EVADE -> {
                boolean punish=s.targetAttacking() && s.distance()<=5.5;
                boolean shoot=s.distance()>=4 && s.distance()<76 && s.energy()>=4_000_000f;
                clear();counter=punish;
                yield punish?Action.CROSS:shoot?Action.ENERGY_BLAST:Action.IDLE;
            }
            default -> Action.IDLE;
        };
    }

    /** Cross the observed travel line briefly, then converge before the attack starts. */
    public BorosNpcBrain.V approach(BorosNpcBrain.V to,BorosNpcBrain.V velocity,int age,int side,double speed) {
        var lead=BorosNpcBrain.intercept(to,velocity,speed);
        double distance=to.length();
        var lateral=new BorosNpcBrain.V(-to.z(),0,to.x()).unit();
        double offset=age<4 && distance>5?side*Math.min(3,distance*.18)*(1-age/4.0):0;
        return lead.add(lateral.mul(offset));
    }
}
