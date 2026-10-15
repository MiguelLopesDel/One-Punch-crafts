package com.onepunchcrafts.content;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.PowerSetDefinition;
import com.onepunchcrafts.api.Technique;
import com.onepunchcrafts.api.ability.Ability;
import com.onepunchcrafts.api.ability.AttackPlan;
import com.onepunchcrafts.api.ability.Timeline;
import com.onepunchcrafts.api.combat.DamageSpec;
import com.onepunchcrafts.api.combat.DamageTier;
import com.onepunchcrafts.api.combat.StrikeDefinition;
import com.onepunchcrafts.api.effect.EffectSpec;
import com.onepunchcrafts.runtime.PowerRegistries;
import com.onepunchcrafts.runtime.ability.DeclarativeAbility;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Garou's martial kit: readable basic pressure, escalating cosmic techniques and authored timelines. */
public final class GarouContent {
    public static final Id POWER_SET = id("powerset/garou");

    public static final Id FLOWING_WATER = id("ability/garou_flowing_water");
    public static final Id HERO_HUNTER = id("ability/garou_hero_hunter");
    public static final Id WHIRLWIND = id("ability/garou_whirlwind");
    public static final Id CROSS = id("ability/garou_cross");
    public static final Id SIDE_KICK = id("ability/garou_side_kick");
    public static final Id UPPERCUT = id("ability/garou_uppercut");
    public static final Id CROSS_FANG = id("ability/garou_cross_fang_dragon_slayer");
    public static final Id GOD_SLAYER = id("ability/garou_god_slayer_instant_attack");
    public static final Id ADAPTATION = id("ability/garou_adaptation");
    public static final Id MONSTERIZATION = id("ability/garou_monsterization");
    public static final Id COSMIC_FEAR_MODE = id("ability/garou_cosmic_fear_mode");
    public static final Id OPPONENT_MODE = id("ability/garou_opponent_mode");
    public static final Id GRAVITY_KNUCKLE = id("ability/garou_gravity_knuckle");
    public static final Id NUCLEAR_FISSION = id("ability/garou_nuclear_fission_fist");
    public static final Id NUCLEAR_GRAVITY_KNUCKLE = id("ability/garou_nuclear_fission_gravity_knuckle");
    public static final Id PORTAL_STRIKE = id("ability/garou_portal_strike");
    public static final Id PORTAL_COMBO = id("ability/garou_portal_combo");
    public static final Id COSMIC_FEAR_BURST = id("ability/garou_cosmic_fear_burst");
    public static final Id GAMMA_RAY_BURST = id("ability/garou_gamma_ray_burst");
    public static final Id COPIED_SERIOUS_PUNCH = id("ability/garou_copied_serious_punch");
    public static final Id COSMIC_CALAMITY = id("ability/garou_cosmic_calamity_combo");

    public static final Id JAB_STRIKE = id("strike/garou_jab");
    public static final Id FLOW_STRIKE = id("strike/garou_flowing_water");
    public static final Id HUNTER_STRIKE = id("strike/garou_hero_hunter");
    public static final Id WHIRLWIND_STRIKE = id("strike/garou_whirlwind");
    public static final Id CROSS_STRIKE = id("strike/garou_cross");
    public static final Id SIDE_KICK_STRIKE = id("strike/garou_side_kick");
    public static final Id UPPERCUT_STRIKE = id("strike/garou_uppercut");
    public static final Id CROSS_FANG_STRIKE = id("strike/garou_cross_fang");
    public static final Id GOD_SLAYER_STRIKE = id("strike/garou_god_slayer");
    public static final Id GRAVITY_STRIKE = id("strike/garou_gravity_knuckle");
    public static final Id NUCLEAR_STRIKE = id("strike/garou_nuclear_fission");
    public static final Id NUCLEAR_GRAVITY_STRIKE = id("strike/garou_nuclear_gravity");
    public static final Id PORTAL_STRIKE_DAMAGE = id("strike/garou_portal");
    public static final Id COSMIC_BURST_STRIKE = id("strike/garou_cosmic_fear_burst");
    public static final Id COSMIC_STRIKE = id("strike/garou_cosmic_burst");
    public static final Id COPIED_SERIOUS_STRIKE = id("strike/garou_copied_serious");
    public static final Id CALAMITY_STRIKE = id("strike/garou_cosmic_calamity");

    public static final Set<Id> GAROU_STRIKES = Set.of(JAB_STRIKE, FLOW_STRIKE, HUNTER_STRIKE, WHIRLWIND_STRIKE,
            CROSS_STRIKE, SIDE_KICK_STRIKE, UPPERCUT_STRIKE, CROSS_FANG_STRIKE, GOD_SLAYER_STRIKE,
            GRAVITY_STRIKE, NUCLEAR_STRIKE, NUCLEAR_GRAVITY_STRIKE, PORTAL_STRIKE_DAMAGE,
            COSMIC_BURST_STRIKE, COSMIC_STRIKE, COPIED_SERIOUS_STRIKE, CALAMITY_STRIKE);

    public static final Id ENERGY = id("resource/garou_cosmic_power");
    public static final Id TAG_GAROU = id("identity/garou");
    public static final Id TAG_ADAPTED = id("state/garou_adapted");
    public static final Id TAG_MONSTER = id("form/garou_monsterized");
    public static final Id TAG_COSMIC = id("form/garou_cosmic_fear");
    public static final Id TAG_MODE = id("state/garou_opponent_mode");
    public static final Id TAG_MODE_SAITAMA = id("state/garou_mode_saitama");
    /** Held while the cosmic power is being handed down: Garou is rooted and cannot be harmed. */
    public static final Id TAG_ASCENDING = id("state/garou_cosmic_ascension");

    public static final Id EFFECT_ADAPTATION = id("effect/garou_adaptation");
    public static final Id EFFECT_MONSTERIZATION = id("effect/garou_monsterization");
    public static final Id EFFECT_COSMIC_FEAR = id("effect/garou_cosmic_fear");
    /**
     * The transformation cinematic. Its expiry hands over {@link #EFFECT_COSMIC_FEAR}, so a skip
     * (explicit removal) and the natural end take the same path.
     */
    public static final Id EFFECT_COSMIC_ASCENSION = id("effect/garou_cosmic_ascension");

    /** Length of the ascension, shared by the server effect and the client cinematic script. */
    public static final int ASCENSION_TICKS = 1070;
    /** When Garou lands from the Moon during the ascension and opens the crater. */
    public static final int ASCENSION_IMPACT_TICK = 960;

    public static final Id CUE_ADAPTATION = id("cue/garou_adaptation");
    public static final Id CUE_FLOW = id("cue/garou_flow");
    public static final Id CUE_WATER_COMBO = id("cue/garou_water_combo");
    public static final Id CUE_WHIRLWIND = id("cue/garou_whirlwind");
    public static final Id CUE_CROSS = id("cue/garou_cross");
    public static final Id CUE_SIDE_KICK = id("cue/garou_side_kick");
    public static final Id CUE_UPPERCUT = id("cue/garou_uppercut");
    public static final Id CUE_CROSS_FANG = id("cue/garou_cross_fang");
    public static final Id CUE_GOD_SLAYER = id("cue/garou_god_slayer");
    public static final Id CUE_GOD_SLAYER_FINISH = id("cue/garou_god_slayer_finish");
    public static final Id CUE_MODE = id("cue/garou_opponent_mode");
    public static final Id CUE_MONSTERIZE = id("cue/garou_monsterize");
    public static final Id CUE_COSMIC_START = id("cue/garou_cosmic_start");
    public static final Id CUE_COSMIC_END = id("cue/garou_cosmic_end");
    public static final Id CUE_ASCENSION_START = id("cue/garou_ascension_start");
    public static final Id CUE_ASCENSION_IMPACT = id("cue/garou_ascension_impact");
    public static final Id CUE_ASCENSION_END = id("cue/garou_ascension_end");
    public static final Id CUE_GRAVITY = id("cue/garou_gravity");
    public static final Id CUE_NUCLEAR = id("cue/garou_nuclear");
    /** The Nuclear Fission Fist goes off: at the punched creature, or where the caster aims. */
    public static final Id CUE_NUCLEAR_DETONATE = id("cue/garou_nuclear_detonate");
    public static final Id CUE_NUCLEAR_GRAVITY = id("cue/garou_nuclear_gravity");
    public static final Id CUE_PORTAL = id("cue/garou_portal");
    public static final Id CUE_PORTAL_COMBO = id("cue/garou_portal_combo");
    public static final Id CUE_COSMIC_FEAR_BURST = id("cue/garou_cosmic_fear_burst");
    public static final Id CUE_COPIED_SERIOUS = id("cue/garou_copied_serious");
    public static final Id CUE_COSMIC_CALAMITY = id("cue/garou_cosmic_calamity");
    public static final Id CUE_GAMMA_CHARGE = id("cue/garou_gamma_charge");
    public static final Id CUE_GAMMA_RAY = id("cue/garou_gamma_ray");
    public static final Id CUE_DASH = id("cue/garou_dash");

    /** A shared original icon keeps the prototype usable before its complete icon set is illustrated. */
    public static final Id ICON = id("textures/gui/techniques/garou_cosmic_fear_mode.png");

    private GarouContent() {}

    public static void register(PowerRegistries registries) {
        registerStrikes(registries);
        registerEffects(registries);
        registerAbilities(registries);
        registerTechniques(registries);
        registries.powerSets.register(POWER_SET, new PowerSetDefinition(POWER_SET, Map.of(),
                Map.of(ENERGY, new PowerSetDefinition.ResourceDefinition(100, 100, 0.08)), Set.of(TAG_GAROU), List.of(
                new PowerSetDefinition.TechniquePage("technique.page.garou_martial", List.of(
                        FLOWING_WATER, HERO_HUNTER, WHIRLWIND, CROSS, SIDE_KICK, UPPERCUT, CROSS_FANG, GOD_SLAYER)),
                new PowerSetDefinition.TechniquePage("technique.page.garou_cosmic", List.of(
                        ADAPTATION, MONSTERIZATION, COSMIC_FEAR_MODE, OPPONENT_MODE, GRAVITY_KNUCKLE,
                        NUCLEAR_FISSION, NUCLEAR_GRAVITY_KNUCKLE, COSMIC_FEAR_BURST)),
                new PowerSetDefinition.TechniquePage("technique.page.garou_spatial", List.of(
                        PORTAL_STRIKE, PORTAL_COMBO, GAMMA_RAY_BURST, COPIED_SERIOUS_PUNCH, COSMIC_CALAMITY))
        )));
    }

    private static void registerStrikes(PowerRegistries registries) {
        registries.strikes.register(JAB_STRIKE, strike(JAB_STRIKE, DamageTier.ENHANCED, 80_000));
        registries.strikes.register(FLOW_STRIKE, strike(FLOW_STRIKE, DamageTier.ENHANCED, 125_000));
        registries.strikes.register(HUNTER_STRIKE, strike(HUNTER_STRIKE, DamageTier.ENHANCED, 210_000));
        registries.strikes.register(WHIRLWIND_STRIKE, strike(WHIRLWIND_STRIKE, DamageTier.ENHANCED, 170_000));
        registries.strikes.register(CROSS_STRIKE, strike(CROSS_STRIKE, DamageTier.ENHANCED, 275_000));
        registries.strikes.register(SIDE_KICK_STRIKE, strike(SIDE_KICK_STRIKE, DamageTier.ENHANCED, 190_000));
        registries.strikes.register(UPPERCUT_STRIKE, strike(UPPERCUT_STRIKE, DamageTier.ENHANCED, 220_000));
        registries.strikes.register(CROSS_FANG_STRIKE, strike(CROSS_FANG_STRIKE, DamageTier.DRAGON, 650_000));
        registries.strikes.register(GOD_SLAYER_STRIKE, strike(GOD_SLAYER_STRIKE, DamageTier.DRAGON, 900_000));
        registries.strikes.register(GRAVITY_STRIKE, strike(GRAVITY_STRIKE, DamageTier.DRAGON, 700_000));
        registries.strikes.register(NUCLEAR_STRIKE, strike(NUCLEAR_STRIKE, DamageTier.DRAGON, 2_200_000));
        registries.strikes.register(NUCLEAR_GRAVITY_STRIKE, strike(NUCLEAR_GRAVITY_STRIKE, DamageTier.DRAGON, 3_500_000));
        registries.strikes.register(PORTAL_STRIKE_DAMAGE, strike(PORTAL_STRIKE_DAMAGE, DamageTier.DRAGON, 850_000));
        registries.strikes.register(COSMIC_BURST_STRIKE, strike(COSMIC_BURST_STRIKE, DamageTier.DRAGON, 1_200_000));
        registries.strikes.register(COSMIC_STRIKE, strike(COSMIC_STRIKE, DamageTier.DRAGON, 7_500_000));
        registries.strikes.register(COPIED_SERIOUS_STRIKE, strike(COPIED_SERIOUS_STRIKE, DamageTier.SERIOUS, 12_000_000));
        registries.strikes.register(CALAMITY_STRIKE, strike(CALAMITY_STRIKE, DamageTier.SERIOUS, 18_000_000));
    }

    private static StrikeDefinition strike(Id id, DamageTier tier, double amount) {
        return new StrikeDefinition(id, new DamageSpec(id, tier, amount, false,
                DamageSpec.IFramePolicy.IGNORE, Set.of()));
    }

    private static void registerEffects(PowerRegistries registries) {
        registries.effects.register(EFFECT_ADAPTATION, timedEffect(EFFECT_ADAPTATION, 100, TAG_ADAPTED, CUE_ADAPTATION));
        registries.effects.register(EFFECT_MONSTERIZATION, timedEffect(EFFECT_MONSTERIZATION, 600, TAG_MONSTER, CUE_MONSTERIZE));
        registries.effects.register(EFFECT_COSMIC_FEAR, new EffectSpec(EFFECT_COSMIC_FEAR, 0, 0,
                EffectSpec.StackPolicy.REFRESH, List.of(new EffectSpec.Operation.ResourceDelta(ENERGY, -100),
                new EffectSpec.Operation.AddTag(TAG_COSMIC), new EffectSpec.Operation.Cue(CUE_COSMIC_START)), List.of(),
                List.of(new EffectSpec.Operation.RemoveTag(TAG_COSMIC), new EffectSpec.Operation.Cue(CUE_COSMIC_END))));
        registries.effects.register(EFFECT_COSMIC_ASCENSION, new EffectSpec(EFFECT_COSMIC_ASCENSION, ASCENSION_TICKS, 0,
                EffectSpec.StackPolicy.REJECT, List.of(new EffectSpec.Operation.AddTag(TAG_ASCENDING),
                new EffectSpec.Operation.Cue(CUE_ASCENSION_START)), List.of(),
                List.of(new EffectSpec.Operation.RemoveTag(TAG_ASCENDING), new EffectSpec.Operation.Cue(CUE_ASCENSION_END))));
    }

    private static EffectSpec timedEffect(Id id, int duration, Id tag, Id cue) {
        return new EffectSpec(id, duration, 0, EffectSpec.StackPolicy.REFRESH,
                List.of(new EffectSpec.Operation.AddTag(tag), new EffectSpec.Operation.Cue(cue)), List.of(),
                List.of(new EffectSpec.Operation.RemoveTag(tag)));
    }

    private static void registerAbilities(PowerRegistries registries) {
        registries.abilities.register(FLOWING_WATER, new DeclarativeAbility(FLOWING_WATER,
                ignored -> Optional.of(AttackPlan.strike(JAB_STRIKE)), ignored -> new Ability.Activation.Scheduled(
                Timeline.builder(id("timeline/garou_water_stream_combo"), 16).cue(0, CUE_WATER_COMBO)
                        .at(1, new Timeline.Command.StrikeCone(FLOW_STRIKE, 4, 42))
                        .at(5, new Timeline.Command.StrikeCone(HUNTER_STRIKE, 4.5, 48))
                        .at(9, new Timeline.Command.StrikeCone(FLOW_STRIKE, 4.5, 52))
                        .at(13, new Timeline.Command.StrikeCone(CROSS_STRIKE, 5, 45)).build())));
        registries.abilities.register(HERO_HUNTER, cast(HERO_HUNTER, Timeline.builder(id("timeline/garou_hero_hunter"), 8)
                .cue(0, CUE_DASH).at(0, new Timeline.Command.Dash(12))
                .at(5, new Timeline.Command.StrikeCone(HUNTER_STRIKE, 5, 42)).build()));
        registries.abilities.register(WHIRLWIND, cast(WHIRLWIND, Timeline.builder(id("timeline/garou_whirlwind"), 12)
                .cue(0, CUE_WHIRLWIND).at(1, new Timeline.Command.StrikeArea(WHIRLWIND_STRIKE, 4, 2))
                .at(5, new Timeline.Command.StrikeArea(WHIRLWIND_STRIKE, 4.5, 2))
                .at(9, new Timeline.Command.StrikeArea(WHIRLWIND_STRIKE, 5, 2.4)).build()));
        registries.abilities.register(CROSS, cast(CROSS, Timeline.builder(id("timeline/garou_cross"), 9)
                .cue(0, CUE_CROSS).at(4, new Timeline.Command.StrikeCone(CROSS_STRIKE, 5, 35)).build()));
        registries.abilities.register(SIDE_KICK, cast(SIDE_KICK, Timeline.builder(id("timeline/garou_side_kick"), 8)
                .cue(0, CUE_SIDE_KICK).at(4, new Timeline.Command.StrikeCone(SIDE_KICK_STRIKE, 5, 38)).build()));
        registries.abilities.register(UPPERCUT, cast(UPPERCUT, Timeline.builder(id("timeline/garou_uppercut"), 9)
                .cue(0, CUE_UPPERCUT).at(5, new Timeline.Command.StrikeCone(UPPERCUT_STRIKE, 4.5, 35)).build()));
        registries.abilities.register(CROSS_FANG, cast(CROSS_FANG, Timeline.builder(id("timeline/garou_cross_fang"), 18)
                .cue(0, CUE_CROSS_FANG).at(4, new Timeline.Command.StrikeCone(FLOW_STRIKE, 5, 55))
                .at(7, new Timeline.Command.StrikeArea(WHIRLWIND_STRIKE, 4, 2))
                .at(12, new Timeline.Command.StrikeCone(CROSS_FANG_STRIKE, 6, 50)).build()));
        registries.abilities.register(GOD_SLAYER, cast(GOD_SLAYER, Timeline.builder(id("timeline/garou_god_slayer"), 16)
                .cue(0, CUE_GOD_SLAYER).at(2, new Timeline.Command.StrikeTarget(GOD_SLAYER_STRIKE, Timeline.TargetRef.PRIMARY))
                .at(4, new Timeline.Command.StrikeTarget(GOD_SLAYER_STRIKE, Timeline.TargetRef.PRIMARY))
                .at(6, new Timeline.Command.StrikeTarget(GOD_SLAYER_STRIKE, Timeline.TargetRef.PRIMARY))
                .cue(9, CUE_GOD_SLAYER_FINISH)
                .at(11, new Timeline.Command.StrikeTarget(GOD_SLAYER_STRIKE, Timeline.TargetRef.PRIMARY)).build()));
        registries.abilities.register(ADAPTATION, cast(ADAPTATION, Timeline.builder(id("timeline/garou_adaptation"), 1)
                .at(0, new Timeline.Command.ApplyEffect(EFFECT_ADAPTATION)).build()));
        registries.abilities.register(MONSTERIZATION, cast(MONSTERIZATION, Timeline.builder(id("timeline/garou_monsterization"), 1)
                .at(0, new Timeline.Command.ApplyEffect(EFFECT_MONSTERIZATION)).build()));
        // Entering the form plays the ascension and the form arrives when it expires; activating
        // again while cosmic is resolved by the sink as the toggle-off.
        registries.abilities.register(COSMIC_FEAR_MODE, cast(COSMIC_FEAR_MODE, Timeline.builder(id("timeline/garou_cosmic_fear"),
                        ASCENSION_TICKS)
                .at(0, new Timeline.Command.ApplyEffect(EFFECT_COSMIC_ASCENSION))
                .cue(ASCENSION_IMPACT_TICK, CUE_ASCENSION_IMPACT).build()));
        registries.abilities.register(OPPONENT_MODE, cast(OPPONENT_MODE, Timeline.builder(id("timeline/garou_opponent_mode"), 8)
                .cue(0, CUE_MODE).build()));
        registries.abilities.register(GRAVITY_KNUCKLE, cast(GRAVITY_KNUCKLE, Timeline.builder(id("timeline/garou_gravity_knuckle"), 14)
                .cue(0, CUE_GRAVITY).cue(7, CUE_GRAVITY)
                .at(10, new Timeline.Command.StrikeTarget(GRAVITY_STRIKE, Timeline.TargetRef.PRIMARY)).build()));
        // A punch with the technique selected sets it off at the creature hit; Z sets it off where the caster aims.
        Timeline nuclear = Timeline.builder(id("timeline/garou_nuclear_fission"), 16)
                .cue(0, CUE_NUCLEAR).cue(10, CUE_NUCLEAR_DETONATE).build();
        registries.abilities.register(NUCLEAR_FISSION, new DeclarativeAbility(NUCLEAR_FISSION,
                ignored -> Optional.of(new AttackPlan(List.of(new AttackPlan.Action.StartTimeline(nuclear)))),
                ignored -> new Ability.Activation.Scheduled(nuclear)));
        registries.abilities.register(NUCLEAR_GRAVITY_KNUCKLE, cast(NUCLEAR_GRAVITY_KNUCKLE,
                Timeline.builder(id("timeline/garou_nuclear_gravity"), 20).cue(0, CUE_NUCLEAR_GRAVITY)
                        .cue(9, CUE_GRAVITY).at(14, new Timeline.Command.StrikeTarget(NUCLEAR_GRAVITY_STRIKE,
                                Timeline.TargetRef.PRIMARY)).build()));
        registries.abilities.register(PORTAL_STRIKE, cast(PORTAL_STRIKE, Timeline.builder(id("timeline/garou_portal_strike"), 12)
                .cue(0, CUE_PORTAL).at(6, new Timeline.Command.StrikeTarget(PORTAL_STRIKE_DAMAGE, Timeline.TargetRef.PRIMARY)).build()));
        registries.abilities.register(PORTAL_COMBO, cast(PORTAL_COMBO, Timeline.builder(id("timeline/garou_portal_combo"), 32)
                .cue(0, CUE_PORTAL_COMBO).at(3, new Timeline.Command.StrikeTarget(PORTAL_STRIKE_DAMAGE, Timeline.TargetRef.PRIMARY))
                .at(7, new Timeline.Command.StrikeTarget(PORTAL_STRIKE_DAMAGE, Timeline.TargetRef.PRIMARY))
                .at(11, new Timeline.Command.StrikeTarget(PORTAL_STRIKE_DAMAGE, Timeline.TargetRef.PRIMARY))
                .at(15, new Timeline.Command.StrikeTarget(PORTAL_STRIKE_DAMAGE, Timeline.TargetRef.PRIMARY))
                .at(19, new Timeline.Command.StrikeTarget(PORTAL_STRIKE_DAMAGE, Timeline.TargetRef.PRIMARY))
                .at(25, new Timeline.Command.StrikeTarget(CROSS_FANG_STRIKE, Timeline.TargetRef.PRIMARY)).build()));
        registries.abilities.register(COSMIC_FEAR_BURST, cast(COSMIC_FEAR_BURST,
                Timeline.builder(id("timeline/garou_cosmic_fear_burst"), 18).cue(0, CUE_COSMIC_FEAR_BURST)
                        .at(6, new Timeline.Command.StrikeArea(COSMIC_BURST_STRIKE, 10, 5)).build()));
        registries.abilities.register(GAMMA_RAY_BURST, cast(GAMMA_RAY_BURST,
                Timeline.builder(id("timeline/garou_gamma_ray_burst"), 42)
                        .cue(0, CUE_GAMMA_CHARGE).cue(42, CUE_GAMMA_RAY).build()));
        registries.abilities.register(COPIED_SERIOUS_PUNCH, cast(COPIED_SERIOUS_PUNCH,
                Timeline.builder(id("timeline/garou_copied_serious"), 26).cue(0, CUE_COPIED_SERIOUS)
                        .at(17, new Timeline.Command.StrikeCylinder(COPIED_SERIOUS_STRIKE, 4, 36)).build()));
        registries.abilities.register(COSMIC_CALAMITY, cast(COSMIC_CALAMITY,
                Timeline.builder(id("timeline/garou_cosmic_calamity"), 58).cue(0, CUE_COSMIC_CALAMITY)
                        .at(3, new Timeline.Command.StrikeTarget(GOD_SLAYER_STRIKE, Timeline.TargetRef.PRIMARY))
                        .at(8, new Timeline.Command.StrikeTarget(FLOW_STRIKE, Timeline.TargetRef.PRIMARY))
                        .at(13, new Timeline.Command.StrikeTarget(WHIRLWIND_STRIKE, Timeline.TargetRef.PRIMARY))
                        .at(20, new Timeline.Command.StrikeTarget(PORTAL_STRIKE_DAMAGE, Timeline.TargetRef.PRIMARY))
                        .cue(28, CUE_GRAVITY).at(35, new Timeline.Command.StrikeTarget(NUCLEAR_STRIKE, Timeline.TargetRef.PRIMARY))
                        .at(47, new Timeline.Command.StrikeTarget(CALAMITY_STRIKE, Timeline.TargetRef.PRIMARY)).build()));
    }

    private static Ability cast(Id id, Timeline timeline) {
        return new DeclarativeAbility(id, ignored -> Optional.empty(), ignored -> new Ability.Activation.Scheduled(timeline));
    }

    private static void registerTechniques(PowerRegistries registries) {
        registries.techniques.register(FLOWING_WATER, combat(FLOWING_WATER, "technique.garou.flowing_water",
                "technique.garou.flowing_water.primary", "technique.garou.flowing_water.active"));
        registerCast(registries, HERO_HUNTER, "technique.garou.hero_hunter");
        registerCast(registries, WHIRLWIND, "technique.garou.whirlwind");
        registerCast(registries, CROSS, "technique.garou.cross");
        registerCast(registries, SIDE_KICK, "technique.garou.side_kick");
        registerCast(registries, UPPERCUT, "technique.garou.uppercut");
        registerCast(registries, CROSS_FANG, "technique.garou.cross_fang");
        registerCast(registries, GOD_SLAYER, "technique.garou.god_slayer");
        registerCast(registries, ADAPTATION, "technique.garou.adaptation");
        registerCast(registries, MONSTERIZATION, "technique.garou.monsterization");
        registerCast(registries, COSMIC_FEAR_MODE, "technique.garou.cosmic_fear_mode",
                "technique.garou.cosmic_fear_mode.active");
        registerCast(registries, OPPONENT_MODE, "technique.garou.opponent_mode", "technique.garou.opponent_mode.active");
        registerCast(registries, GRAVITY_KNUCKLE, "technique.garou.gravity_knuckle");
        registries.techniques.register(NUCLEAR_FISSION, combat(NUCLEAR_FISSION, "technique.garou.nuclear_fission",
                "technique.garou.nuclear_fission.primary", "technique.garou.nuclear_fission.active"));
        registerCast(registries, NUCLEAR_GRAVITY_KNUCKLE, "technique.garou.nuclear_gravity_knuckle");
        registerCast(registries, PORTAL_STRIKE, "technique.garou.portal_strike");
        registerCast(registries, PORTAL_COMBO, "technique.garou.portal_combo");
        registerCast(registries, COSMIC_FEAR_BURST, "technique.garou.cosmic_fear_burst");
        registerCast(registries, GAMMA_RAY_BURST, "technique.garou.gamma_ray_burst");
        registerCast(registries, COPIED_SERIOUS_PUNCH, "technique.garou.copied_serious_punch");
        registerCast(registries, COSMIC_CALAMITY, "technique.garou.cosmic_calamity");
    }

    private static Technique combat(Id id, String name, String primary, String active) {
        return new Technique(id, Optional.of(id), new Technique.ActiveAction.Cast(id),
                new Technique.Presentation(name, Optional.of(primary), Optional.of(active), ICON));
    }

    private static void registerCast(PowerRegistries registries, Id id, String name) {
        registerCast(registries, id, name, "technique.action.activate");
    }

    private static void registerCast(PowerRegistries registries, Id id, String name, String active) {
        registries.techniques.register(id, new Technique(id, Optional.empty(), new Technique.ActiveAction.Cast(id),
                new Technique.Presentation(name, Optional.empty(), Optional.of(active), ICON)));
    }

    private static Id id(String path) { return new Id("onepunchcrafts", path); }
}
