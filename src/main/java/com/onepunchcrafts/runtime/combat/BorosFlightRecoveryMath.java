package com.onepunchcrafts.runtime.combat;

/** Obstruction retries are level-triggered, so held movement never requires a new key press. */
public final class BorosFlightRecoveryMath {
    public record State(int blockedTicks,int cooldown) {}
    public record Step(State state,boolean request) {}
    private BorosFlightRecoveryMath() {}
    public static Step step(State previous,boolean obstructed) {
        int cooldown=Math.max(0,previous.cooldown()-1);
        int blocked=obstructed?previous.blockedTicks()+1:0;
        boolean request=blocked>=2 && cooldown==0;
        return new Step(new State(blocked,request?5:cooldown),request);
    }
}
