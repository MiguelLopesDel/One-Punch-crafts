package com.onepunchcrafts.runtime.combat;

/**
 * Boros regenerates with his energy, as in the manga: he regrows an arm "by focusing his energy", re-forms
 * after Consecutive Normal Punches tear him apart, and dies only once that energy is spent (or to a blow that
 * disintegrates every cell: a Serious blow or a Collapsing Star Roaring Cannon). Every point of health he
 * regrows costs ENERGY_PER_HEALTH energy, so his energy is a reserve of life: a full tank is worth
 * ENERGY / ENERGY_PER_HEALTH health on top of his body.
 */
public final class BorosRegeneration {
    private BorosRegeneration() {}

    /** Energy spent per point of health regrown. */
    public static final double ENERGY_PER_HEALTH = 1.5;
    /** A body torn apart re-forms "almost immediately": one second. */
    public static final int REBUILD_TICKS = 20;
    /** What is left of a body torn apart: the eye he re-forms from. */
    public static final float TORN_HEALTH = 1;

    /** Energy a heal of `health` points costs. */
    public static double cost(double health) {
        return Math.max(0, health) * ENERGY_PER_HEALTH;
    }

    /** How much of a wanted heal the energy pays for. */
    public static double affordable(double wanted, double energy) {
        return Math.max(0, Math.min(wanted, energy / ENERGY_PER_HEALTH));
    }

    /** Health the full tank of energy can regrow: the reserve on top of his body. */
    public static double reserve(double energy) {
        return energy / ENERGY_PER_HEALTH;
    }

    /** Full rebuilds of his body a given energy pays for. */
    public static double rebuilds(double energy, double maxHealth) {
        return maxHealth > 0 ? energy / cost(maxHealth) : 0;
    }

    /**
     * A blow that is not definitive. `damage` is the blow after his defense; `tornApart` means the blow
     * would kill him and he survives on TORN_HEALTH, paying `energyCost` for the cells it destroyed beyond
     * his body; `dies` means the energy could not pay for them.
     */
    public record Blow(float damage, double energyCost, boolean tornApart, boolean dies) {}

    public static Blow absorb(float damage, float health, double energy) {
        if (!(damage >= health)) return new Blow(damage, 0, false, false);
        double excess = damage - (health - TORN_HEALTH);
        double cost = cost(excess);
        if (cost > energy) return new Blow(damage, energy, false, true);
        return new Blow(Math.max(0, health - TORN_HEALTH), cost, true, false);
    }
}
