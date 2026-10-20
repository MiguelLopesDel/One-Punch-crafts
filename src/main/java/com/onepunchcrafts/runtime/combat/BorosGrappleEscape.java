package com.onepunchcrafts.runtime.combat;

import java.util.ArrayDeque;

/** Actual victim-attributed damage in the last 100 simulation ticks; healing does not erase landed hits. */
public final class BorosGrappleEscape {
    public static final int WINDOW_TICKS=100;
    public static final double REQUIRED_SHARE=.10;
    private record Hit(long tick,double damage) {}
    private final ArrayDeque<Hit> hits=new ArrayDeque<>();
    private double total;
    public void clear(){hits.clear();total=0;}
    public boolean hit(long tick,double damage,double maxHealth) {
        while(!hits.isEmpty() && hits.peekFirst().tick()<=tick-WINDOW_TICKS)total-=hits.removeFirst().damage();
        if(Double.isFinite(damage) && damage>0) {
            double combined=damage;
            if(!hits.isEmpty() && hits.peekLast().tick()==tick)combined+=hits.removeLast().damage();
            hits.addLast(new Hit(tick,combined));total+=damage;
        }
        return Double.isFinite(maxHealth) && maxHealth>0 && total>=maxHealth*REQUIRED_SHARE;
    }
}
