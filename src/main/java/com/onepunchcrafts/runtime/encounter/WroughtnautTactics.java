package com.onepunchcrafts.runtime.encounter;

/**
 * How to fight Mowzie's Mobs' Ferrous Wroughtnaut by its own rules:
 * - it only attacks someone within 3.5 blocks, in front of it and about level with it; after a few
 *   sweeps (or by chance) it brings its axe down vertically;
 * - the axe then sticks in the ground (ticks 27 to 84 of that attack): it cannot turn, and only then does
 *   it take damage, and only from behind, outside the 220 degrees in front of it.
 * So the fighter baits its attacks from the front, and when the axe sticks he goes round and strikes its
 * back.
 */
public final class WroughtnautTactics {
    private WroughtnautTactics() {}

    /** Where he baits it: close in front, inside its 3.5-block reach. */
    public static final double BAIT_DISTANCE = 2.2;
    /** Where he strikes from: right behind it. */
    public static final double FLANK_DISTANCE = 2.5;
    /** Its armored front (Mowzie's arc): blows from within this many degrees of its facing are refused. */
    public static final float FRONT_ARC = 220;

    public enum Move {
        /** Its axe is stuck: get behind it and strike. */
        FLANK,
        /** Stand close in front so it attacks, until it brings the axe down. */
        BAIT
    }

    /** Where to go (x, z) and what for. */
    public record Plan(Move move, double x, double z) {}

    public static Plan decide(boolean vulnerable, double bossX, double bossZ, float bodyYaw) {
        double forwardX = -Math.sin(Math.toRadians(bodyYaw)), forwardZ = Math.cos(Math.toRadians(bodyYaw));
        if (vulnerable) {
            // Mowzie's angle test wraps unevenly: for some facings dead behind is refused. Search outward from
            // dead behind for a spot its own test accepts.
            for (int offset = 0; offset <= 120; offset += 10) {
                for (int side : new int[]{1, -1}) {
                    double angle = Math.toRadians(bodyYaw + 180 + side * offset);
                    double x = bossX - Math.sin(angle) * FLANK_DISTANCE, z = bossZ + Math.cos(angle) * FLANK_DISTANCE;
                    if (behind(bossX, bossZ, bodyYaw, x, z)) return new Plan(Move.FLANK, x, z);
                    if (offset == 0) break;
                }
            }
            return new Plan(Move.FLANK, bossX - forwardX * FLANK_DISTANCE, bossZ - forwardZ * FLANK_DISTANCE);
        }
        return new Plan(Move.BAIT, bossX + forwardX * BAIT_DISTANCE, bossZ + forwardZ * BAIT_DISTANCE);
    }

    /** Whether a blow from (x, z) lands on its back: Mowzie's own angle test, with the same arithmetic. */
    public static boolean behind(double bossX, double bossZ, float bodyYaw, double x, double z) {
        float hit = (float) ((Math.atan2(z - bossZ, x - bossX) * (180.0 / Math.PI) - 90.0) % 360.0);
        float facing = bodyYaw % 360.0F;
        if (hit < 0) hit += 360;
        if (facing < 0) facing += 360;
        float relative = hit - facing;
        return (!(relative <= FRONT_ARC / 2) || !(relative >= -FRONT_ARC / 2))
                && !(relative >= 360 - FRONT_ARC / 2) && !(relative <= -FRONT_ARC + 45);
    }
}
