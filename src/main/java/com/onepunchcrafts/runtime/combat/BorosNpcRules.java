package com.onepunchcrafts.runtime.combat;

/** Combat decisions and authored beats shared by the boss, model and offline preview. */
public final class BorosNpcRules {
    public static final double HEALTH = BorosMitigationInterceptor.MAX_HEALTH;
    public static final double CROSS_MULTIPLIER=1.65;
    public static final float ENERGY = 1_000_000_000f;
    public static final double ARMOR_LOSS_SHARE=.15;
    public static final float ARMOR_BREAK = (float)(HEALTH*ARMOR_LOSS_SHARE);
    public enum Action {
        IDLE(0, 0), JAB(6, 2), CROSS(7, 3), KICK(10, 4), RUSH(21, 3),
        DASH(12, 0), ORBIT(20, 0), BACKSTEP(14, 0), GUARD(14, 0), ENERGY_BLAST(14, 5), CHEST_BEAM(30, 12),
        REGENERATE(100, 0), RELEASE(32, 20), METEORIC_BURST(36, 24), CSRC(134, 90), INTERCEPT(10, 0), AERIAL_KNEE(18, 7), GRAB_DRIVE(BorosNpcGrappleRules.END, BorosNpcGrappleRules.CONTACT), WATCH(36,0), SIDESTEP(12,0), TAUNT(40,0), STANDOFF(20,0);
        public final int duration, contact;
        Action(int duration, int contact) { this.duration = duration; this.contact = contact; }
        public boolean melee() { return this == JAB || this == CROSS || this == KICK || this == RUSH || this == AERIAL_KNEE; }
        public boolean rooted() { return this == RELEASE || this == METEORIC_BURST || this == CSRC || this == CHEST_BEAM || this == TAUNT || this == WATCH; }
        public boolean hits(int age) {
            return this == RUSH ? age >= 3 && age <= 18 && age % 3 == 0 : melee() && age == contact;
        }
    }
    public record Situation(int form, double healthShare, double distance, float energy,
                            boolean visible, boolean targetAttacking, boolean recentlyHurt,
                            boolean regenerated, boolean usedUltimate, int exchanges,
                            int combatTicks, int variant, Action previous) {}

    public static boolean canTaunt(double distance){return Double.isFinite(distance) && distance>=10 && distance<=24;}
    public static double shotMultiplier(Action action,int form) {
        return action==Action.CHEST_BEAM?(form==2?18:9)/4.0:10;
    }
    public static double blastRadius(int form) { return form==2?5:0; }
    public static double blastMultiplier(int form,double distance) {
        double radius=blastRadius(form);
        return radius>0 && Double.isFinite(distance)?3*Math.max(0,1-Math.max(0,distance)/radius):0;
    }
    public static int contact(Action action,int form) { return action==Action.ENERGY_BLAST && form==2?3:action.contact; }
    public static boolean tracksShot(Action action,int age) { return tracksShot(action,age,1); }
    public static boolean tracksShot(Action action,int age,int form) {
        return age<(action==Action.CHEST_BEAM?action.contact-4:contact(action,form));
    }
    public static boolean shotHits(Action action,int age) { return shotHits(action,age,1); }
    public static boolean shotHits(Action action,int age,int form) {
        return action==Action.ENERGY_BLAST?age==contact(action,form)
                :action==Action.CHEST_BEAM && age>=action.contact && age<=action.contact+9
                        && (age-action.contact)%3==0;
    }
    public static boolean releaseArmor(double health,double maxHealth) {
        return Double.isFinite(health) && Double.isFinite(maxHealth) && maxHealth>0 && health>=0
                && health<maxHealth*(1-ARMOR_LOSS_SHARE);
    }
    private BorosNpcRules() {}

    public static double attack(int form) { return 100_000 * (form == 2 ? 8 : form == 1 ? 3 : 1); }

    /**
     * Extra ticks armored Boros holds a melee blow fully chambered before it lands, against an opponent he is only
     * testing: the blow can be seen coming and parried on reaction. A rival, and the released forms, get none.
     */
    public static int windupHold(Action action, int form, BorosOpponentTier tier) {
        if (form != 0 || !action.melee() || tier == BorosOpponentTier.RIVAL) return 0;
        return tier == BorosOpponentTier.PREY ? 6 : 4;
    }

    /**
     * Fastest he moves, in blocks per tick, at an opponent on the ground he is not fighting seriously: still faster
     * than a running player, but no longer across any gap in a tick or two. Unbounded for a rival.
     */
    public static double restrainedSpeed(BorosOpponentTier tier) {
        return tier == BorosOpponentTier.PREY ? .55 : tier == BorosOpponentTier.CONTENDER ? .9 : Double.POSITIVE_INFINITY;
    }

    /** The tick of the action's first contact. */
    static int firstContact(Action action) { return action == Action.RUSH ? 3 : action.contact; }

    /**
     * The authored age of an action that holds its wind-up: it runs as written up to the tick before contact,
     * stays there for {@code hold} ticks, then carries on. Everything timed by age (contact, recovery, the
     * model's pose) shifts with it.
     */
    public static float authoredAge(Action action, float raw, int hold) {
        if (hold <= 0) return raw;
        int chambered = firstContact(action) - 1;
        if (raw <= chambered) return raw;
        return Math.max(chambered, raw - hold);
    }

}
