package com.onepunchcrafts.runtime.combat;

/**
 * Every number behind Boros' damage, given and taken, in one place: the player pack, the NPC, the damage
 * pipeline's interceptor and the balance sheet all read these instead of keeping copies.
 */
public final class BorosDamageRules {
    private BorosDamageRules() {}

    // ---------------------------------------------------------------- damage taken

    /** Share of a blow Boros actually takes: armored 55%, released 75%, Meteoric Burst 65%. */
    public static double taken(int form) {
        return switch (form) { case 1 -> .75; case 2 -> .65; default -> .55; };
    }
    /**
     * No ordinary blow takes more than this share of his maximum health (Serious ones aside). High enough
     * that one of Saitama's Normal Punches breaks the armor (ARMOR_LOSS_SHARE), as in the manga.
     */
    public static final double MAX_SHARE_PER_HIT = .25;
    /** The NPC heals 1/this of his maximum health every tick: full in 600 s armored, 240 s released, 60 s Meteoric. */
    public static int npcRegenDivisor(int form) {
        return switch (form) { case 1 -> 4800; case 2 -> 1200; default -> 12000; };
    }
    /** A frontal guarded blow lands at this share (NPC). */
    public static final double GUARD_TAKEN = .35;

    // ---------------------------------------------------------------- the NPC's blows

    /** The NPC's base attack, the unit every multiplier below applies to. */
    public static final double NPC_ATTACK = 100_000;
    public static final double NPC_JAB = 1, NPC_CROSS = BorosNpcRules.CROSS_MULTIPLIER, NPC_KICK = 2.2, NPC_KNEE = 5,
            NPC_GRAB = .7, NPC_DRIVE_PUNCH = BorosNpcRules.CROSS_MULTIPLIER;
    /** Rush: six contacts (ticks 3 to 18, every 3), the last one a kick. */
    public static final int NPC_RUSH_CONTACTS = 6;
    /** A counter strike hits harder: armored by 80%, released forms by 25%. */
    public static double npcCounter(int form) { return form == 0 ? 1.8 : 1.25; }
    /** The chest beam lands in this many timed contacts. */
    public static final int NPC_CHEST_BEAM_CONTACTS = 4;

    // ---------------------------------------------------------------- the player's blows

    /** The player Boros' base attack before his form's scale. */
    public static final double PLAYER_ATTACK = 100_000;
    /** The player Boros' attack scale per form: armored 1, released 3, Meteoric Burst 8. */
    public static double playerFormScale(int form) {
        return switch (form) { case 1 -> 3; case 2 -> 8; default -> 1; };
    }
    /** Energy projection: ten times the attack. */
    public static final double PLAYER_PROJECTION = 10;
    /** Roaring cannon: 9 times the attack, 18 in Meteoric Burst. */
    public static double playerRoaringCannon(boolean meteoric) { return meteoric ? 18 : 9; }
    /** Collapsing Star Roaring Cannon: direct, backblast and shockwave scales with their floors. */
    public static final double CSRC_DIRECT = 500, CSRC_BACKBLAST = 220, CSRC_SHOCKWAVE = 300;
    public static final float CSRC_MIN_DIRECT = 50_000_000f, CSRC_MIN_BACKBLAST = 60_000_000f, CSRC_MIN_SHOCKWAVE = 80_000_000f;
    /**
     * Area pulses of shockwave damage every half second while the craters are carved: at least
     * CSRC_MIN_PULSES, at most CSRC_MAX_PULSES. The first CSRC_FULL_PULSES bite in full, the rest
     * at CSRC_SOFT_PULSE. The impact disc and the beam corridor pulse separately, so a target in
     * both is hit twice per pulse.
     */
    public static final int CSRC_MIN_PULSES = 24, CSRC_MAX_PULSES = 360, CSRC_FULL_PULSES = 6;
    public static final float CSRC_SOFT_PULSE = 0.55f;
    public static final long CSRC_PULSE_INTERVAL_MS = 500L;
}
