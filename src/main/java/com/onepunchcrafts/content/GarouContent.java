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
import com.onepunchcrafts.runtime.combat.MartialString;
import com.onepunchcrafts.runtime.ability.DeclarativeAbility;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Garou's martial kit: readable basic pressure, escalating cosmic techniques and authored timelines. */
public final class GarouContent {
    public static final Id POWER_SET = id("powerset/garou");

    public static final Id FLOWING_WATER = id("ability/garou_flowing_water");
    public static final Id WHIRLWIND = id("ability/garou_whirlwind");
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

    /** Phenomenon reproduction and spatial powers acquired with Cosmic Fear Mode. */
    public static final Set<Id> COSMIC_TECHNIQUES = Set.of(GRAVITY_KNUCKLE, NUCLEAR_FISSION,
            NUCLEAR_GRAVITY_KNUCKLE, PORTAL_STRIKE, PORTAL_COMBO, COSMIC_FEAR_BURST,
            GAMMA_RAY_BURST, COPIED_SERIOUS_PUNCH, COSMIC_CALAMITY);

    /** Keep save identifiers and prototype assets, but withhold unfinished mechanics/presentation. */
    public static final Set<Id> DEFERRED_TECHNIQUES = Set.of(OPPONENT_MODE, PORTAL_STRIKE, PORTAL_COMBO,
            COSMIC_FEAR_BURST, GAMMA_RAY_BURST, COPIED_SERIOUS_PUNCH, COSMIC_CALAMITY);

    public static final Id HEAVY_STRIKE = id("strike/garou_heavy_punch");
    public static final Id JAB_STRIKE = id("strike/garou_jab");
    public static final Id FLOW_STRIKE = id("strike/garou_flowing_water");
    // Retain the legacy damage identifier; Hero Hunter is no longer a selectable technique.
    public static final Id MARTIAL_STRIKE = id("strike/garou_hero_hunter");
    public static final Id WHIRLWIND_STRIKE = id("strike/garou_whirlwind");
    public static final Id CROSS_STRIKE = id("strike/garou_cross");
    public static final Id SIDE_KICK_STRIKE = id("strike/garou_side_kick");
    public static final Id UPPERCUT_STRIKE = id("strike/garou_uppercut");
    public static final Id CROSS_FANG_STRIKE = id("strike/garou_cross_fang");
    /** The Cross Fang assault's two alternating blows: Bang's flowing water and Bomb's cutting wind. */
    public static final Id CROSS_FANG_FLOW_STRIKE = id("strike/garou_cross_fang_flow");
    public static final Id CROSS_FANG_CUT_STRIKE = id("strike/garou_cross_fang_cut");
    public static final Id GOD_SLAYER_STRIKE = id("strike/garou_god_slayer");
    /** One blow of the God Slayer storm, on everyone around. */
    public static final Id GOD_SLAYER_STORM_STRIKE = id("strike/garou_god_slayer_storm");
    public static final Id GRAVITY_STRIKE = id("strike/garou_gravity_knuckle");
    /** The singularity crushing whoever is caught in its core, every half second. */
    public static final Id GRAVITY_CRUSH_STRIKE = id("strike/garou_gravity_crush");
    /** The singularity's collapse at the end, on everyone near it. */
    public static final Id GRAVITY_COLLAPSE_STRIKE = id("strike/garou_gravity_collapse");
    public static final Id NUCLEAR_STRIKE = id("strike/garou_nuclear_fission");
    public static final Id NUCLEAR_GRAVITY_STRIKE = id("strike/garou_nuclear_gravity");
    /** A fission burst swallowed by the Nuclear Fission Gravity Knuckle's singularity, on those held in it. */
    public static final Id NUCLEAR_GRAVITY_BURST_STRIKE = id("strike/garou_nuclear_gravity_burst");
    public static final Id PORTAL_STRIKE_DAMAGE = id("strike/garou_portal");
    public static final Id COSMIC_BURST_STRIKE = id("strike/garou_cosmic_fear_burst");
    public static final Id COSMIC_STRIKE = id("strike/garou_cosmic_burst");
    public static final Id COPIED_SERIOUS_STRIKE = id("strike/garou_copied_serious");
    public static final Id CALAMITY_STRIKE = id("strike/garou_cosmic_calamity");

    public static final Id MONSTER_ARM_STRIKE = id("strike/garou_monster_arm");
    public static final Set<Id> GAROU_STRIKES = Set.of(HEAVY_STRIKE, MONSTER_ARM_STRIKE, JAB_STRIKE, GOD_SLAYER_STORM_STRIKE, FLOW_STRIKE, CROSS_FANG_FLOW_STRIKE, CROSS_FANG_CUT_STRIKE, MARTIAL_STRIKE, WHIRLWIND_STRIKE,
            CROSS_STRIKE, SIDE_KICK_STRIKE, UPPERCUT_STRIKE, CROSS_FANG_STRIKE, GOD_SLAYER_STRIKE,
            GRAVITY_STRIKE, GRAVITY_CRUSH_STRIKE, GRAVITY_COLLAPSE_STRIKE, NUCLEAR_STRIKE, NUCLEAR_GRAVITY_STRIKE, NUCLEAR_GRAVITY_BURST_STRIKE, PORTAL_STRIKE_DAMAGE,
            COSMIC_BURST_STRIKE, COSMIC_STRIKE, COPIED_SERIOUS_STRIKE, CALAMITY_STRIKE);

    public static final Id ENERGY = id("resource/garou_cosmic_power");
    public static final Id TAG_GAROU = id("identity/garou");
    public static final Id TAG_ADAPTED = id("state/garou_adapted");
    public static final List<Id> MONSTER_STAGE_TAGS = List.of(id("form/garou_partial"),
            id("form/garou_carapace"), id("form/garou_winged"), id("form/garou_four_armed"));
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
    /** Cross Fang, first phase: the flowing stance that deflects a blow. */
    public static final Id CUE_CROSS_FANG = id("cue/garou_cross_fang");
    /** Cross Fang, second phase: the unbroken assault, piercing if the flow deflected something. */
    public static final Id CUE_CROSS_FANG_ASSAULT = id("cue/garou_cross_fang_assault");
    /** Each assault blow, landing or not: its sound and its crescent (scale: 0 water, 1 wind). */
    public static final Id CUE_CROSS_FANG_BEAT = id("cue/garou_cross_fang_beat");

    /*
     * Cross Fang Dragon Slayer Fist (Garou improvises it against Darkshine, ch. 130, after a blow
     * breaks through his guard: an unbroken assault that pressures an "unbreakable" defence). In
     * ticks: a flowing stance first, then the alternating assault, then the crossing fangs.
     */
    public static final int CROSS_FANG_FLOW_TICKS = 10;
    public static final int CROSS_FANG_ASSAULT_HITS = 6;
    /**
     * When each assault blow lands, in ticks after the stance: the rhythm accelerates (4, 3, 3, 2, 2
     * ticks apart) while each arm still gets at least 4 ticks between its blows, so every pose reads;
     * then a 4-tick wind-up before the fangs, so the finisher reads.
     */
    private static final int[] CROSS_FANG_HIT_OFFSETS = {2, 6, 9, 12, 14, 16};
    public static final int CROSS_FANG_WIND_UP = 4;
    public static final int CROSS_FANG_FINISHER_AT = CROSS_FANG_FLOW_TICKS
            + CROSS_FANG_HIT_OFFSETS[CROSS_FANG_HIT_OFFSETS.length - 1] + CROSS_FANG_WIND_UP;
    public static final int CROSS_FANG_TICKS = CROSS_FANG_FINISHER_AT + 7;
    /** Recharge from activation: a decisive answer, not a repeated blow; shorter when the flow deflected. */
    public static final int CROSS_FANG_COOLDOWN = 160;
    public static final int CROSS_FANG_COOLDOWN_DEFLECTED = 100;
    public static final Id CUE_GOD_SLAYER = id("cue/garou_god_slayer");
    public static final Id CUE_GOD_SLAYER_FINISH = id("cue/garou_god_slayer_finish");
    /** Each blow of the storm, landing or not: its sound and its strikes (color: the blow's index). */
    public static final Id CUE_GOD_SLAYER_BEAT = id("cue/garou_god_slayer_beat");

    /*
     * God Slayer Instant Attack: a component of the Monster Calamity God Slayer Fist, "a rapid series
     * of strikes"; the style debuts overpowering Flashy Flash and Platinum Sperm at once (ch. ~160).
     * Here: a storm of blows on everyone around, held in place so even the fastest cannot slip out,
     * ending in one instant blow that throws them all off. In ticks.
     */
    public static final int GOD_SLAYER_STANCE = 3;
    public static final int GOD_SLAYER_BLOWS = 15;
    public static final int GOD_SLAYER_SPACING = 2;
    public static final int GOD_SLAYER_FINISHER_AT = GOD_SLAYER_STANCE + (GOD_SLAYER_BLOWS - 1) * GOD_SLAYER_SPACING + 4;
    public static final int GOD_SLAYER_TICKS = GOD_SLAYER_FINISHER_AT + 5;
    /** Reach of the storm around Garou, horizontally and vertically, in blocks. */
    public static final double GOD_SLAYER_RADIUS = 4;
    public static final double GOD_SLAYER_HEIGHT = 2.5;
    public static final int GOD_SLAYER_COOLDOWN = 240;
    public static final Id CUE_MODE = id("cue/garou_opponent_mode");
    public static final Id CUE_MONSTERIZE = id("cue/garou_monsterize");
    public static final Id CUE_COSMIC_START = id("cue/garou_cosmic_start");
    public static final Id CUE_COSMIC_END = id("cue/garou_cosmic_end");
    public static final Id CUE_ASCENSION_START = id("cue/garou_ascension_start");
    public static final Id CUE_ASCENSION_IMPACT = id("cue/garou_ascension_impact");
    public static final Id CUE_ASCENSION_END = id("cue/garou_ascension_end");
    public static final Id CUE_GRAVITY = id("cue/garou_gravity");
    /** Gravity Knuckle: the field gathers around the fist, then the punch lands and leaves a singularity. */
    public static final Id CUE_GRAVITY_CHARGE = id("cue/garou_gravity_charge");
    public static final Id CUE_GRAVITY_IMPACT = id("cue/garou_gravity_impact");
    public static final int GRAVITY_IMPACT_AT = 3;
    /** Gravity Knuckle's Z: a barrage of punches, each opening a small singularity just ahead. */
    public static final Id CUE_GRAVITY_BARRAGE = id("cue/garou_gravity_barrage");
    public static final Id CUE_GRAVITY_BARRAGE_BLOW = id("cue/garou_gravity_barrage_blow");
    public static final int GRAVITY_BARRAGE_BLOWS = 5, GRAVITY_BARRAGE_FIRST = 6, GRAVITY_BARRAGE_SPACING = 4;
    /** How long the punch's singularity and the barrage's small ones last, and how often their core crushes. */
    public static final int GRAVITY_WELL_LIFE = 60, GRAVITY_BARRAGE_WELL_LIFE = 40, GRAVITY_CRUSH_INTERVAL = 10;
    public static final Id CUE_NUCLEAR = id("cue/garou_nuclear");
    /** The Nuclear Fission Fist goes off: at the punched creature, or where the caster aims. */
    public static final Id CUE_NUCLEAR_DETONATE = id("cue/garou_nuclear_detonate");
    public static final Id CUE_NUCLEAR_GRAVITY = id("cue/garou_nuclear_gravity");
    /**
     * Nuclear Fission Gravity Knuckle: a barrage, gravity in the right hand and fission in the left. The
     * right opens a singularity on the target and drags it tighter; the left's fission bursts fall into
     * it; at the end it can hold no more and lets everything go in one atomic explosion.
     */
    public static final Id CUE_NUCLEAR_GRAVITY_BLOW = id("cue/garou_nuclear_gravity_blow");
    public static final Id CUE_NUCLEAR_GRAVITY_RELEASE = id("cue/garou_nuclear_gravity_release");
    public static final int NUCLEAR_GRAVITY_BLOWS = 6, NUCLEAR_GRAVITY_FIRST = 4, NUCLEAR_GRAVITY_SPACING = 4,
            NUCLEAR_GRAVITY_RELEASE_AT = 30;
    public static final Id CUE_PORTAL = id("cue/garou_portal");
    public static final Id CUE_PORTAL_COMBO = id("cue/garou_portal_combo");
    public static final Id CUE_COSMIC_FEAR_BURST = id("cue/garou_cosmic_fear_burst");
    public static final Id CUE_COPIED_SERIOUS = id("cue/garou_copied_serious");
    public static final Id CUE_COSMIC_CALAMITY = id("cue/garou_cosmic_calamity");
    public static final Id CUE_GAMMA_CHARGE = id("cue/garou_gamma_charge");
    public static final Id CUE_GAMMA_RAY = id("cue/garou_gamma_ray");

    /** Where a primary blow falls in Garou's basic string (0 jab, 1 jab, 2 finisher); set by the adapter. */
    public static final String PARAM_MARTIAL_HIT = "martial_hit";
    /** Which finisher ends the string (a {@link MartialString.Finisher} ordinal); set by the adapter. */
    public static final String PARAM_MARTIAL_FINISHER = "martial_finisher";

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
                        FLOWING_WATER, WHIRLWIND, CROSS_FANG, GOD_SLAYER)),
                new PowerSetDefinition.TechniquePage("technique.page.garou_forms", List.of(
                        MONSTERIZATION, COSMIC_FEAR_MODE, OPPONENT_MODE)),
                new PowerSetDefinition.TechniquePage("technique.page.garou_cosmic", List.of(
                        GRAVITY_KNUCKLE, NUCLEAR_FISSION, NUCLEAR_GRAVITY_KNUCKLE, COSMIC_FEAR_BURST)),
                new PowerSetDefinition.TechniquePage("technique.page.garou_spatial", List.of(
                        PORTAL_STRIKE, PORTAL_COMBO, GAMMA_RAY_BURST, COPIED_SERIOUS_PUNCH, COSMIC_CALAMITY))
        )));
    }

    private static void registerStrikes(PowerRegistries registries) {
        registries.strikes.register(HEAVY_STRIKE, strike(HEAVY_STRIKE, DamageTier.ENHANCED, 350_000));
        registries.strikes.register(JAB_STRIKE, strike(JAB_STRIKE, DamageTier.ENHANCED, 80_000));
        registries.strikes.register(FLOW_STRIKE, strike(FLOW_STRIKE, DamageTier.ENHANCED, 125_000));
        registries.strikes.register(CROSS_FANG_FLOW_STRIKE, strike(CROSS_FANG_FLOW_STRIKE, DamageTier.ENHANCED, 310_000));
        registries.strikes.register(CROSS_FANG_CUT_STRIKE, strike(CROSS_FANG_CUT_STRIKE, DamageTier.ENHANCED, 310_000));
        registries.strikes.register(MARTIAL_STRIKE, strike(MARTIAL_STRIKE, DamageTier.ENHANCED, 210_000));
        registries.strikes.register(WHIRLWIND_STRIKE, strike(WHIRLWIND_STRIKE, DamageTier.ENHANCED, 140_000));
        registries.strikes.register(CROSS_STRIKE, strike(CROSS_STRIKE, DamageTier.ENHANCED, 275_000));
        registries.strikes.register(SIDE_KICK_STRIKE, strike(SIDE_KICK_STRIKE, DamageTier.ENHANCED, 190_000));
        registries.strikes.register(UPPERCUT_STRIKE, strike(UPPERCUT_STRIKE, DamageTier.ENHANCED, 220_000));
        registries.strikes.register(CROSS_FANG_STRIKE, strike(CROSS_FANG_STRIKE, DamageTier.DRAGON, 650_000));
        registries.strikes.register(MONSTER_ARM_STRIKE, strike(MONSTER_ARM_STRIKE, DamageTier.ENHANCED, 40_000));
        registries.strikes.register(GOD_SLAYER_STRIKE, strike(GOD_SLAYER_STRIKE, DamageTier.DRAGON, 900_000));
        registries.strikes.register(GOD_SLAYER_STORM_STRIKE, strike(GOD_SLAYER_STORM_STRIKE, DamageTier.ENHANCED, 140_000));
        registries.strikes.register(GRAVITY_STRIKE, strike(GRAVITY_STRIKE, DamageTier.DRAGON, 700_000));
        registries.strikes.register(GRAVITY_CRUSH_STRIKE, strike(GRAVITY_CRUSH_STRIKE, DamageTier.DRAGON, 120_000));
        registries.strikes.register(GRAVITY_COLLAPSE_STRIKE, strike(GRAVITY_COLLAPSE_STRIKE, DamageTier.DRAGON, 400_000));
        registries.strikes.register(NUCLEAR_STRIKE, strike(NUCLEAR_STRIKE, DamageTier.DRAGON, 2_200_000));
        registries.strikes.register(NUCLEAR_GRAVITY_STRIKE, strike(NUCLEAR_GRAVITY_STRIKE, DamageTier.DRAGON, 3_500_000));
        registries.strikes.register(NUCLEAR_GRAVITY_BURST_STRIKE, strike(NUCLEAR_GRAVITY_BURST_STRIKE, DamageTier.DRAGON, 600_000));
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
        // The primary is Garou's basic string, jab, jab, then a cross, side kick or uppercut
        // (MartialString); the adapter sends the place of each blow and the finisher held.
        registries.abilities.register(FLOWING_WATER, new DeclarativeAbility(FLOWING_WATER,
                context -> Optional.of(AttackPlan.strike(martialStrike(context))),
                ignored -> new Ability.Activation.Scheduled(
                Timeline.builder(id("timeline/garou_water_stream_combo"), 16).cue(0, CUE_WATER_COMBO)
                        .at(1, new Timeline.Command.StrikeCone(FLOW_STRIKE, 4, 42))
                        .at(5, new Timeline.Command.StrikeCone(MARTIAL_STRIKE, 4.5, 48))
                        .at(9, new Timeline.Command.StrikeCone(FLOW_STRIKE, 4.5, 52))
                        .at(13, new Timeline.Command.StrikeCone(CROSS_STRIKE, 5, 45)).build())));
        Timeline windJab = Timeline.builder(id("timeline/garou_wind_slash"), 5)
                .cue(0, CUE_WHIRLWIND)
                .at(1, new Timeline.Command.StrikeSweep(WHIRLWIND_STRIKE, 4.5, 1.6, 0.20, -50)).build();
        Timeline windCombo = Timeline.builder(id("timeline/garou_whirlwind"), 10)
                .cue(0, CUE_WHIRLWIND)
                .at(1, new Timeline.Command.StrikeSweep(WHIRLWIND_STRIKE, 6, 2.2, 0.25, -50))
                .at(4, new Timeline.Command.StrikeSweep(WHIRLWIND_STRIKE, 6, 2.2, 0.25, 50))
                .at(7, new Timeline.Command.StrikeSweep(WHIRLWIND_STRIKE, 6, 2.2, 0.25, 0)).build();
        registries.abilities.register(WHIRLWIND, new DeclarativeAbility(WHIRLWIND,
                ignored -> Optional.of(new AttackPlan(List.of(new AttackPlan.Action.StartTimeline(windJab)))),
                ignored -> new Ability.Activation.Scheduled(windCombo)));
        registries.abilities.register(CROSS_FANG, cast(CROSS_FANG, crossFangTimeline()));
        registries.abilities.register(GOD_SLAYER, cast(GOD_SLAYER, godSlayerTimeline()));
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
        // A punch (click) lands through the impact cue on the creature hit and opens the singularity
        // there; Z throws a barrage whose every blow opens a small one just ahead (GravityWells).
        Timeline gravityPunch = Timeline.builder(id("timeline/garou_gravity_knuckle"), 8)
                .cue(0, CUE_GRAVITY_CHARGE).cue(GRAVITY_IMPACT_AT, CUE_GRAVITY_IMPACT).build();
        Timeline.Builder barrage = Timeline.builder(id("timeline/garou_gravity_barrage"),
                GRAVITY_BARRAGE_FIRST + GRAVITY_BARRAGE_BLOWS * GRAVITY_BARRAGE_SPACING + 4).cue(0, CUE_GRAVITY_BARRAGE);
        for (int blow = 0; blow < GRAVITY_BARRAGE_BLOWS; blow++)
            barrage.at(GRAVITY_BARRAGE_FIRST + blow * GRAVITY_BARRAGE_SPACING,
                    new Timeline.Command.Cue(CUE_GRAVITY_BARRAGE_BLOW, new Timeline.Params(1, blow, "")));
        Timeline gravityBarrage = barrage.build();
        registries.abilities.register(GRAVITY_KNUCKLE, new DeclarativeAbility(GRAVITY_KNUCKLE,
                ignored -> Optional.of(new AttackPlan(List.of(new AttackPlan.Action.StartTimeline(gravityPunch)))),
                ignored -> new Ability.Activation.Scheduled(gravityBarrage)));
        // A punch with the technique selected sets it off at the creature hit; Z sets it off where the caster aims.
        Timeline nuclear = Timeline.builder(id("timeline/garou_nuclear_fission"), 16)
                .cue(0, CUE_NUCLEAR).cue(10, CUE_NUCLEAR_DETONATE).build();
        registries.abilities.register(NUCLEAR_FISSION, new DeclarativeAbility(NUCLEAR_FISSION,
                ignored -> Optional.of(new AttackPlan(List.of(new AttackPlan.Action.StartTimeline(nuclear)))),
                ignored -> new Ability.Activation.Scheduled(nuclear)));
        Timeline.Builder nuclearGravity = Timeline.builder(id("timeline/garou_nuclear_gravity"), NUCLEAR_GRAVITY_RELEASE_AT + 4)
                .cue(0, CUE_NUCLEAR_GRAVITY);
        for (int blow = 0; blow < NUCLEAR_GRAVITY_BLOWS; blow++)
            nuclearGravity.at(NUCLEAR_GRAVITY_FIRST + blow * NUCLEAR_GRAVITY_SPACING,
                    new Timeline.Command.Cue(CUE_NUCLEAR_GRAVITY_BLOW, new Timeline.Params(1, blow, "")));
        registries.abilities.register(NUCLEAR_GRAVITY_KNUCKLE, cast(NUCLEAR_GRAVITY_KNUCKLE,
                nuclearGravity.cue(NUCLEAR_GRAVITY_RELEASE_AT, CUE_NUCLEAR_GRAVITY_RELEASE).build()));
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

    private static Id martialStrike(com.onepunchcrafts.api.ability.AbilityContext context) {
        int hit = (int) Math.round(context.parameters().getOrDefault(PARAM_MARTIAL_HIT, 0.0));
        if (!MartialString.isFinisher(hit)) return JAB_STRIKE;
        int finisher = (int) Math.round(context.parameters().getOrDefault(PARAM_MARTIAL_FINISHER, 0.0));
        MartialString.Finisher[] all = MartialString.Finisher.values();
        return switch (all[Math.max(0, Math.min(all.length - 1, finisher))]) {
            case CROSS -> CROSS_STRIKE;
            case SIDE_KICK -> SIDE_KICK_STRIKE;
            case UPPERCUT -> UPPERCUT_STRIKE;
        };
    }

    /** The tick (from activation) of storm blow `blow`. */
    public static int godSlayerBlowTick(int blow) {
        return GOD_SLAYER_STANCE + blow * GOD_SLAYER_SPACING;
    }

    /** Stance, then a storm of blows on everyone around (each one seen and heard), then the instant blow. */
    public static final Id TIMELINE_GOD_SLAYER = id("timeline/garou_god_slayer");

    static Timeline godSlayerTimeline() {
        Timeline.Builder timeline = Timeline.builder(TIMELINE_GOD_SLAYER, GOD_SLAYER_TICKS).cue(0, CUE_GOD_SLAYER);
        for (int blow = 0; blow < GOD_SLAYER_BLOWS; blow++) {
            timeline.at(godSlayerBlowTick(blow), new Timeline.Command.Cue(CUE_GOD_SLAYER_BEAT, new Timeline.Params(1, blow, "")));
            timeline.at(godSlayerBlowTick(blow),
                    new Timeline.Command.StrikeArea(GOD_SLAYER_STORM_STRIKE, GOD_SLAYER_RADIUS, GOD_SLAYER_HEIGHT));
        }
        return timeline.cue(GOD_SLAYER_FINISHER_AT, CUE_GOD_SLAYER_FINISH)
                .at(GOD_SLAYER_FINISHER_AT, new Timeline.Command.StrikeArea(GOD_SLAYER_STRIKE, GOD_SLAYER_RADIUS, GOD_SLAYER_HEIGHT))
                .build();
    }

    /** The tick (from activation) of assault blow `hit`. */
    public static int crossFangHitTick(int hit) {
        return CROSS_FANG_FLOW_TICKS + CROSS_FANG_HIT_OFFSETS[hit];
    }

    /** Flow, then six alternating water and wind blows, a wind-up, then the crossing fangs. */
    static Timeline crossFangTimeline() {
        Timeline.Builder timeline = Timeline.builder(id("timeline/garou_cross_fang"), CROSS_FANG_TICKS)
                .cue(0, CUE_CROSS_FANG).cue(CROSS_FANG_FLOW_TICKS, CUE_CROSS_FANG_ASSAULT);
        for (int hit = 0; hit < CROSS_FANG_ASSAULT_HITS; hit++) {
            boolean water = hit % 2 == 0;
            // every blow is seen and heard, landing or not; the strike then hits whoever is there
            timeline.at(crossFangHitTick(hit), new Timeline.Command.Cue(CUE_CROSS_FANG_BEAT,
                    new Timeline.Params(water ? 0 : 1, hit, "")));
            timeline.at(crossFangHitTick(hit), new Timeline.Command.StrikeCone(
                    water ? CROSS_FANG_FLOW_STRIKE : CROSS_FANG_CUT_STRIKE, 4.5, 50));
        }
        return timeline.at(CROSS_FANG_FINISHER_AT, new Timeline.Command.StrikeCone(CROSS_FANG_STRIKE, 6, 50)).build();
    }

    private static Ability cast(Id id, Timeline timeline) {
        return new DeclarativeAbility(id, ignored -> Optional.empty(), ignored -> new Ability.Activation.Scheduled(timeline));
    }

    private static void registerTechniques(PowerRegistries registries) {
        registries.techniques.register(FLOWING_WATER, combat(FLOWING_WATER, "technique.garou.flowing_water",
                "technique.garou.flowing_water.primary", "technique.garou.flowing_water.active"));
        registries.techniques.register(WHIRLWIND, combat(WHIRLWIND, "technique.garou.whirlwind",
                "technique.garou.whirlwind.primary", "technique.garou.whirlwind.active"));
        registerCast(registries, CROSS_FANG, "technique.garou.cross_fang", "technique.garou.cross_fang.active");
        registerCast(registries, GOD_SLAYER, "technique.garou.god_slayer", "technique.garou.god_slayer.active");
        registerCast(registries, ADAPTATION, "technique.garou.adaptation");
        registerCast(registries, MONSTERIZATION, "technique.garou.monsterization");
        registerCast(registries, COSMIC_FEAR_MODE, "technique.garou.cosmic_fear_mode",
                "technique.garou.cosmic_fear_mode.active");
        registerCast(registries, OPPONENT_MODE, "technique.garou.opponent_mode", "technique.garou.opponent_mode.active");
        registries.techniques.register(GRAVITY_KNUCKLE, combat(GRAVITY_KNUCKLE, "technique.garou.gravity_knuckle",
                "technique.garou.gravity_knuckle.primary", "technique.garou.gravity_knuckle.active"));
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
                new Technique.Presentation(name, Optional.of(primary), Optional.of(active), icon(id)), requirements(id));
    }

    private static void registerCast(PowerRegistries registries, Id id, String name) {
        registerCast(registries, id, name, "technique.action.activate");
    }

    private static void registerCast(PowerRegistries registries, Id id, String name, String active) {
        registries.techniques.register(id, new Technique(id, Optional.empty(), new Technique.ActiveAction.Cast(id),
                new Technique.Presentation(name, Optional.empty(), Optional.of(active), icon(id)), requirements(id),
                id.equals(MONSTERIZATION) ? Set.of(TAG_COSMIC, TAG_ASCENDING) : Set.of())
                .withEnabled(!DEFERRED_TECHNIQUES.contains(id)));
    }

    private static Id icon(Id technique) {
        if(DEFERRED_TECHNIQUES.contains(technique) || technique.equals(ADAPTATION))return ICON;
        String name=technique.path().substring(technique.path().lastIndexOf('/')+1);
        return id("textures/gui/techniques/"+name+"_art.png");
    }

    private static Set<Id> requirements(Id technique) {
        return COSMIC_TECHNIQUES.contains(technique) ? Set.of(TAG_COSMIC) : Set.of();
    }

    /**
     * How long each technique without a recharge of its own can be repeated before tiring
     * (TechniqueFatigue): uses in a quick burst, and seconds to recover fully. Forms, modes and the
     * basic string are not fatigued; Cross Fang and God Slayer keep their recharge instead.
     */
    private static final Map<Id, com.onepunchcrafts.runtime.combat.TechniqueFatigue.Profile> FATIGUE = Map.ofEntries(
            Map.entry(FLOWING_WATER, fatigue(5, 6)),
            Map.entry(WHIRLWIND, fatigue(5, 6)),
            Map.entry(GRAVITY_KNUCKLE, fatigue(4, 10)),
            Map.entry(NUCLEAR_FISSION, fatigue(3, 12)),
            Map.entry(NUCLEAR_GRAVITY_KNUCKLE, fatigue(2, 14)),
            Map.entry(PORTAL_STRIKE, fatigue(4, 8)),
            Map.entry(PORTAL_COMBO, fatigue(2, 10)),
            Map.entry(COSMIC_FEAR_BURST, fatigue(3, 10)),
            Map.entry(GAMMA_RAY_BURST, fatigue(3, 10)),
            Map.entry(COPIED_SERIOUS_PUNCH, fatigue(1, 20)),
            Map.entry(COSMIC_CALAMITY, fatigue(1, 30)));

    public static Optional<com.onepunchcrafts.runtime.combat.TechniqueFatigue.Profile> fatigue(Id technique) {
        return Optional.ofNullable(FATIGUE.get(technique));
    }

    private static com.onepunchcrafts.runtime.combat.TechniqueFatigue.Profile fatigue(int uses, double seconds) {
        return new com.onepunchcrafts.runtime.combat.TechniqueFatigue.Profile(uses, seconds);
    }

    private static Id id(String path) { return new Id("onepunchcrafts", path); }
}
