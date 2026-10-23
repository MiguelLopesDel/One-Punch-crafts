package com.onepunchcrafts.runtime.combat;

/**
 * How seriously Boros fights an opponent. In the manga he is bored until someone can stand up to him: a lesser
 * opponent gets the armored form's tests, readable blows and patience; only a rival gets everything he has.
 * - PREY: human Garou and the first carapace stage, or anyone as tough as they are.
 * - CONTENDER: Garou's second and third stages, or anyone as tough as they are.
 * - RIVAL: Saitama, another Boros, fully monstrous or cosmic Garou, a boss he has a playbook for, or anyone as
 *   tough as fully monstrous Garou.
 */
public enum BorosOpponentTier {
    PREY, CONTENDER, RIVAL;

    /** The Garou stages from which he is a contender, and a rival. */
    static final int CONTENDER_STAGE = 2, RIVAL_STAGE = 4;

    /**
     * @param rivalByNature Saitama, a Boros, or a boss with an encounter playbook
     * @param garouStage    Garou's monster stage, or -1 for anyone who is not Garou
     */
    public static BorosOpponentTier of(boolean rivalByNature, int garouStage, boolean cosmic, double maxHealth) {
        if (rivalByNature) return RIVAL;
        if (garouStage >= 0) {
            if (cosmic || garouStage >= RIVAL_STAGE) return RIVAL;
            return garouStage >= CONTENDER_STAGE ? CONTENDER : PREY;
        }
        // Anyone else is measured against the toughness of those stages.
        if (!(maxHealth < GarouMonsterizationRules.health(RIVAL_STAGE))) return RIVAL;
        return maxHealth >= GarouMonsterizationRules.health(CONTENDER_STAGE) ? CONTENDER : PREY;
    }
}
