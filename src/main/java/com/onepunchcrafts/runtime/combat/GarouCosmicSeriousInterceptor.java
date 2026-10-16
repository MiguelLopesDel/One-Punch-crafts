package com.onepunchcrafts.runtime.combat;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.combat.DamageContext;
import com.onepunchcrafts.api.combat.DamageInterceptor;
import com.onepunchcrafts.api.combat.DamageSpec;
import com.onepunchcrafts.api.combat.DamageStage;
import com.onepunchcrafts.api.combat.DamageTier;

import java.util.HashSet;
import java.util.Set;

/**
 * Cosmic Garou withstands Serious blows: each takes a fiftieth of his life, instead of the outright
 * kill a Serious blow forces on anything still standing. A fixed share, not a huge health pool (Minecraft
 * keeps health as a float: at the 10^17 such a pool would need, every lesser blow would round to
 * nothing). Saitama's own Serious Punch, Garou's copy of it and the Cosmic Calamity alike.
 */
public final class GarouCosmicSeriousInterceptor implements DamageInterceptor {
    public static final Id COSMIC_TARGET = Id.parse("onepunchcrafts:form/garou_cosmic_fear");
    /** Marks a blow whose amount is already a fixed share of the target's life: nothing reduces it further. */
    public static final Id FIXED_SHARE = Id.parse("onepunchcrafts:damage/fixed_share");
    private static final Id ID = Id.parse("onepunchcrafts:interceptor/garou_cosmic_serious");

    @Override public Id id() { return ID; }
    @Override public DamageStage stage() { return DamageStage.INCOMING; }
    @Override public int order() { return 110; }

    @Override
    public DamageContext intercept(DamageContext context) {
        DamageSpec spec = context.spec();
        if (spec.tier() != DamageTier.SERIOUS || !context.target().hasTag(COSMIC_TARGET)) return context;
        Set<Id> tags = new HashSet<>(spec.tags());
        tags.add(FIXED_SHARE);
        return context.withSpec(new DamageSpec(spec.strikeId(), DamageTier.DRAGON,
                GarouMonsterizationRules.COSMIC_HEALTH / GarouMonsterizationRules.SERIOUS_HITS_TO_FELL_COSMIC,
                false, DamageSpec.IFramePolicy.IGNORE, tags));
    }
}
