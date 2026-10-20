package com.onepunchcrafts.runtime.combat;

/** Shared floor policy: propulsion padding and gravity must never excavate footing. */
public final class BorosNpcGrounding {
    private BorosNpcGrounding() {}
    public static double supportY(double feetY) {
        // Downward excavation belongs to a deliberate terrain attack, never locomotion.
        return feetY+.08;
    }
    public static double movementY(boolean flying,double loadedY,double clippedY) {
        // Ground travel must let Entity.move observe the vertical collision and set onGround.
        return flying?clippedY:loadedY;
    }
    public static boolean flight(boolean previous,int form,boolean engaged,boolean supported,double altitudeGap) {
        if(!engaged)return false;
        // Armor affects performance, not the ability to reach an airborne opponent.
        if(form>0 || altitudeGap>1.25)return true;
        return previous && (!supported || Math.abs(altitudeGap)>.6);
    }
}
