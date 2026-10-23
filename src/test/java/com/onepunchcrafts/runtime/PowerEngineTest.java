package com.onepunchcrafts.runtime;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.Technique;
import com.onepunchcrafts.api.ability.Ability;
import com.onepunchcrafts.api.ability.AbilityContext;
import com.onepunchcrafts.api.ability.Timeline;
import com.onepunchcrafts.api.combat.DamageSpec;
import com.onepunchcrafts.api.effect.EffectSpec;
import com.onepunchcrafts.content.ConsecutiveNormalPunches;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.content.BorosContent;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.runtime.combat.MartialString;
import com.onepunchcrafts.api.presentation.VfxProfile;
import com.onepunchcrafts.runtime.ability.AbilityBook;
import com.onepunchcrafts.runtime.state.PowerState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PowerEngineTest {
    @Test
    void borosUsesWheelPagesAndTechniqueIdsWithoutMutatingLegacySelection() {
        PowerRegistries registries = new PowerRegistries();
        BorosContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, BorosContent.POWER_SET);
        RecordingSink sink = new RecordingSink();

        Ability.Activation activation = engine.activate(state, BorosContent.ENERGY_PROJECTION,
                context(state), sink);

        assertInstanceOf(Ability.Activation.Scheduled.class, activation);
        assertEquals(2, registries.powerSets.require(BorosContent.POWER_SET).techniquePages().size());
        assertTrue(registries.powerSets.require(BorosContent.POWER_SET).techniquePages().stream()
                .allMatch(page -> page.techniques().size() <= 8));
        assertTrue(sink.emissions.stream().anyMatch(emission -> emission.step().command()
                instanceof Timeline.Command.Cue cue && cue.cueId().equals(BorosContent.ENERGY_PROJECTION)));
    }

    @Test
    void garouRegistersACompactWheelAndKeepsHisCosmicFormOnTheSharedTimeline() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        RecordingSink sink = new RecordingSink();

        assertTrue(engine.primaryAttack(state, context(state), sink));
        assertEquals(List.of(GarouContent.JAB_STRIKE), sink.strikes);
        Ability.Activation cosmic = engine.activate(state, GarouContent.COSMIC_FEAR_MODE, context(state), sink);

        assertInstanceOf(Ability.Activation.Scheduled.class, cosmic);
        assertTrue(sink.emissions.stream().anyMatch(emission -> emission.step().command()
                instanceof Timeline.Command.ApplyEffect effect && effect.effectId().equals(GarouContent.EFFECT_COSMIC_ASCENSION)));
        assertEquals(100, state.resources().current(GarouContent.ENERGY));
        assertEquals(125_000, registries.strikes.require(GarouContent.FLOW_STRIKE).damage().amount());
        assertEquals(7_500_000, registries.strikes.require(GarouContent.COSMIC_STRIKE).damage().amount());
        assertTrue(registries.powerSets.require(GarouContent.POWER_SET).techniquePages().stream()
                .allMatch(page -> page.techniques().size() <= 8));
    }

    @Test
    void garouAscensionHandsTheFormOverTheSameWayWhenItEndsOrIsSkipped() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        EffectSpec ascension = registries.effects.require(GarouContent.EFFECT_COSMIC_ASCENSION);
        List<EffectSpec.Operation> handover = List.of(new EffectSpec.Operation.RemoveTag(GarouContent.TAG_ASCENDING),
                new EffectSpec.Operation.Cue(GarouContent.CUE_ASCENSION_END));

        com.onepunchcrafts.runtime.state.EffectContainer natural = new com.onepunchcrafts.runtime.state.EffectContainer();
        List<EffectSpec.Operation> naturalOps = new ArrayList<>();
        natural.apply(ascension, 100, naturalOps::add);
        assertEquals(List.of(new EffectSpec.Operation.AddTag(GarouContent.TAG_ASCENDING),
                new EffectSpec.Operation.Cue(GarouContent.CUE_ASCENSION_START)), naturalOps);
        naturalOps.clear();
        natural.tick(100 + GarouContent.ASCENSION_TICKS - 1, naturalOps::add);
        assertTrue(naturalOps.isEmpty());
        natural.tick(100 + GarouContent.ASCENSION_TICKS, naturalOps::add);
        assertEquals(handover, naturalOps);

        com.onepunchcrafts.runtime.state.EffectContainer skipped = new com.onepunchcrafts.runtime.state.EffectContainer();
        List<EffectSpec.Operation> skippedOps = new ArrayList<>();
        skipped.apply(ascension, 100, op -> {});
        assertTrue(skipped.remove(GarouContent.EFFECT_COSMIC_ASCENSION, skippedOps::add));
        assertEquals(handover, skippedOps);
        // A second activation mid-ascension cannot restart it.
        skipped.apply(ascension, 100, op -> {});
        assertTrue(!skipped.apply(ascension, 110, op -> {}));
    }

    @Test
    void vfxPreferencesArePerTechniqueAndSurviveCharacterAssignment() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);
        BorosContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        state.vfxPreferences().set(SaitamaContent.NORMAL_PUNCH, VfxProfile.ORIGINAL);

        engine.assign(state, SaitamaContent.POWER_SET);
        engine.assign(state, BorosContent.POWER_SET);

        assertEquals(VfxProfile.ORIGINAL, state.vfxPreferences().get(SaitamaContent.NORMAL_PUNCH));
        assertEquals(VfxProfile.NEW, state.vfxPreferences().get(SaitamaContent.DASH));
    }
    @Test
    void selectionRoutesPrimaryButNeverBecomesStrikeIdentity() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, SaitamaContent.POWER_SET);
        engine.selectRelative(state, 1);
        RecordingSink sink = new RecordingSink();

        assertTrue(engine.primaryAttack(state, context(state), sink));
        assertEquals(List.of(SaitamaContent.NORMAL_STRIKE), sink.strikes);
    }

    @Test
    void togglesAreDeclaredTechniquesNotAnonymousAbilities() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, SaitamaContent.POWER_SET);

        engine.activate(state, SaitamaContent.SERIOUS_FART, context(state), new RecordingSink());
        assertTrue(state.tags().contains(SaitamaContent.TAG_SERIOUS_FART));
    }

    @Test
    void techniqueKeepsPrimaryAndActiveInputsDistinct() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);

        Technique normal = registries.techniques.require(SaitamaContent.NORMAL_PUNCH);

        assertEquals(Optional.of(SaitamaContent.NORMAL_PUNCH), normal.primaryAbility());
        assertEquals(new Technique.ActiveAction.Cast(SaitamaContent.NORMAL_PUNCH), normal.activeAction());
        assertEquals("technique.saitama.normal_punch.primary",
                normal.presentation().primaryKey().orElseThrow());
        assertEquals("technique.saitama.normal_punch.active",
                normal.presentation().activeKey().orElseThrow());
    }

    @Test
    void quickSwapAlternatesTheTwoMostRecentTechniques() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, SaitamaContent.POWER_SET);
        engine.select(state, SaitamaContent.NORMAL_PUNCH);
        engine.select(state, SaitamaContent.SERIOUS_PUNCH);

        assertEquals(SaitamaContent.NORMAL_PUNCH, engine.swapPrevious(state));
        assertEquals(SaitamaContent.SERIOUS_PUNCH, state.abilities().previousTechnique());
        assertEquals(SaitamaContent.SERIOUS_PUNCH, engine.swapPrevious(state));
    }

    @Test
    void powerSetExposesWheelSizedTechniquePages() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);

        var pages = registries.powerSets.require(SaitamaContent.POWER_SET).techniquePages();

        assertEquals(3, pages.size());
        assertTrue(pages.stream().allMatch(page -> page.techniques().size() <= 8));
        assertEquals(List.of(SaitamaContent.WEAK_PUNCH, SaitamaContent.NORMAL_PUNCH,
                SaitamaContent.SERIOUS_PUNCH), pages.get(0).techniques().subList(0, 3));
    }

    @Test
    void theOrbitTableFlipIsOnlyOfferedInDevelopment() {
        PowerRegistries release = new PowerRegistries();
        SaitamaContent.register(release);
        assertTrue(release.powerSets.require(SaitamaContent.POWER_SET).techniquePages().stream()
                .noneMatch(page -> page.techniques().contains(SaitamaContent.ORBIT_TABLE_FLIP)));
        assertFalse(release.techniques.ids().contains(SaitamaContent.ORBIT_TABLE_FLIP));

        PowerRegistries development = new PowerRegistries();
        SaitamaContent.register(development, true);
        assertTrue(development.powerSets.require(SaitamaContent.POWER_SET).techniquePages().stream()
                .anyMatch(page -> page.techniques().contains(SaitamaContent.ORBIT_TABLE_FLIP)));
    }

    @Test
    void absoluteWheelAdjustmentIsClampedAndSnappedByTheDomain() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, SaitamaContent.POWER_SET);

        assertEquals(237, engine.setAdjustment(state, SaitamaContent.SPEED, 237.4));
        assertEquals(500, engine.setAdjustment(state, SaitamaContent.SPEED, 900));
        assertEquals(0, engine.setAdjustment(state, SaitamaContent.SPEED, -20));
    }

    @Test
    void consecutiveNormalPunchesAccelerateAcrossTheWholeAoeCone() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, SaitamaContent.POWER_SET);
        RecordingSink sink = new RecordingSink();

        Ability.Activation activation = engine.activate(state, SaitamaContent.NORMAL_PUNCH,
                context(state), sink);
        assertInstanceOf(Ability.Activation.Scheduled.class, activation);
        for (long tick = 11; tick <= 110; tick++) engine.tick(state, tick, sink);

        List<Timeline.Command.StrikeCone> waves = sink.emissions.stream()
                .map(emission -> emission.step().command())
                .filter(Timeline.Command.StrikeCone.class::isInstance)
                .map(Timeline.Command.StrikeCone.class::cast)
                .toList();
        List<Integer> waveTicks = sink.emissions.stream()
                .filter(emission -> emission.step().command() instanceof Timeline.Command.StrikeCone)
                .map(emission -> emission.step().tick())
                .toList();

        assertEquals(ConsecutiveNormalPunches.WAVE_TICKS, waveTicks);
        assertTrue(waves.stream().allMatch(wave -> wave.strikeId().equals(SaitamaContent.NORMAL_BARRAGE_STRIKE)));
        assertTrue(waves.stream().allMatch(wave -> wave.range() == ConsecutiveNormalPunches.RANGE
                && wave.halfAngleDegrees() == ConsecutiveNormalPunches.HALF_ANGLE_DEGREES));
        assertTrue(waveTicks.get(1) - waveTicks.get(0)
                > waveTicks.get(waveTicks.size() - 1) - waveTicks.get(waveTicks.size() - 2));

        List<Id> cues = sink.emissions.stream()
                .map(emission -> emission.step().command())
                .filter(Timeline.Command.Cue.class::isInstance)
                .map(Timeline.Command.Cue.class::cast)
                .map(Timeline.Command.Cue::cueId)
                .toList();
        assertTrue(cues.contains(SaitamaContent.CUE_BARRAGE_FINISH));
        assertTrue(cues.contains(SaitamaContent.CUE_BARRAGE_END));

        var damage = registries.strikes.require(SaitamaContent.NORMAL_BARRAGE_STRIKE).damage();
        assertEquals(DamageSpec.IFramePolicy.IGNORE, damage.iFramePolicy());
        assertTrue(damage.tags().contains(SaitamaContent.TAG_BARRAGE_HIT));
    }

    @Test
    void garouFinishesHisBasicStringWithTheHeldFinisherInsteadOfWheelTechniques() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        RecordingSink sink = new RecordingSink();

        for (MartialString.Finisher finisher : MartialString.Finisher.values())
            for (int hit = 0; hit < MartialString.LENGTH; hit++)
                assertTrue(engine.primaryAttack(state, new AbilityContext("actor", 10 + hit, Optional.of("target"), List.of(),
                        state.powerSetId(), Map.of(GarouContent.PARAM_MARTIAL_HIT, (double) hit,
                        GarouContent.PARAM_MARTIAL_FINISHER, (double) finisher.ordinal())), sink));
        assertEquals(List.of(
                GarouContent.JAB_STRIKE, GarouContent.JAB_STRIKE, GarouContent.CROSS_STRIKE,
                GarouContent.JAB_STRIKE, GarouContent.JAB_STRIKE, GarouContent.SIDE_KICK_STRIKE,
                GarouContent.JAB_STRIKE, GarouContent.JAB_STRIKE, GarouContent.UPPERCUT_STRIKE), sink.strikes);
        // the finishers are no longer techniques on the wheel
        for (String retired : List.of("ability/garou_cross", "ability/garou_side_kick", "ability/garou_uppercut")) {
            Id old = new Id("onepunchcrafts", retired);
            assertFalse(registries.techniques.ids().contains(old), retired);
            assertFalse(registries.abilities.ids().contains(old), retired);
            assertTrue(registries.powerSets.require(GarouContent.POWER_SET).techniquePages().stream()
                    .noneMatch(page -> page.techniques().contains(old)), retired);
        }
    }

    @Test
    void crossFangFlowsThenAlternatesWaterAndWindThenCrossesItsFangs() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        RecordingSink sink = new RecordingSink();

        Ability.Activation activation = engine.activate(state, GarouContent.CROSS_FANG,
                new AbilityContext("actor", 100, Optional.of("target"), List.of(), state.powerSetId(), Map.of()), sink);
        Timeline timeline = assertInstanceOf(Ability.Activation.Scheduled.class, activation).timeline();
        List<Timeline.Step> steps = timeline.steps();
        assertEquals(new Timeline.Command.Cue(GarouContent.CUE_CROSS_FANG, Timeline.Params.EMPTY), steps.get(0).command());
        assertEquals(0, steps.get(0).tick());
        assertTrue(steps.stream().anyMatch(step -> step.tick() == GarouContent.CROSS_FANG_FLOW_TICKS
                && step.command() instanceof Timeline.Command.Cue cue && cue.cueId().equals(GarouContent.CUE_CROSS_FANG_ASSAULT)));
        List<Id> assault = steps.stream().filter(step -> step.command() instanceof Timeline.Command.StrikeCone)
                .map(step -> ((Timeline.Command.StrikeCone) step.command()).strikeId()).toList();
        assertEquals(List.of(GarouContent.CROSS_FANG_FLOW_STRIKE, GarouContent.CROSS_FANG_CUT_STRIKE,
                GarouContent.CROSS_FANG_FLOW_STRIKE, GarouContent.CROSS_FANG_CUT_STRIKE,
                GarouContent.CROSS_FANG_FLOW_STRIKE, GarouContent.CROSS_FANG_CUT_STRIKE,
                GarouContent.CROSS_FANG_STRIKE), assault);
        // every blow lands after the stance closes, and the fangs last
        assertTrue(steps.stream().filter(step -> step.command() instanceof Timeline.Command.StrikeCone)
                .allMatch(step -> step.tick() > GarouContent.CROSS_FANG_FLOW_TICKS && step.tick() <= GarouContent.CROSS_FANG_FINISHER_AT));
    }

    @Test
    void godSlayerStormsEveryoneAroundThenFinishesThemAllAtOnce() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        Ability.Activation activation = engine.activate(state, GarouContent.GOD_SLAYER,
                new AbilityContext("actor", 100, Optional.empty(), List.of(), state.powerSetId(), Map.of()), new RecordingSink());
        List<Timeline.Step> steps = assertInstanceOf(Ability.Activation.Scheduled.class, activation).timeline().steps();
        List<Timeline.Command.StrikeArea> areas = steps.stream().filter(s -> s.command() instanceof Timeline.Command.StrikeArea)
                .map(s -> (Timeline.Command.StrikeArea) s.command()).toList();
        assertEquals(GarouContent.GOD_SLAYER_BLOWS + 1, areas.size());
        assertTrue(areas.subList(0, GarouContent.GOD_SLAYER_BLOWS).stream()
                .allMatch(a -> a.strikeId().equals(GarouContent.GOD_SLAYER_STORM_STRIKE)));
        assertEquals(GarouContent.GOD_SLAYER_STRIKE, areas.get(areas.size() - 1).strikeId());
        // no target needed: it storms whoever is around
        assertTrue(areas.stream().allMatch(a -> a.horizontalRadius() == GarouContent.GOD_SLAYER_RADIUS));
        long beats = steps.stream().filter(s -> s.command() instanceof Timeline.Command.Cue c
                && c.cueId().equals(GarouContent.CUE_GOD_SLAYER_BEAT)).count();
        assertEquals(GarouContent.GOD_SLAYER_BLOWS, beats, "every blow is seen and heard, landing or not");
    }

    @Test
    void aRechargingAbilityIsRejectedUntilItsTickAndOthersAreNotAffected() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        RecordingSink sink = new RecordingSink();
        state.abilities().cooldown(GarouContent.CROSS_FANG, 100 + GarouContent.CROSS_FANG_COOLDOWN);

        Ability.Activation early = engine.activate(state, GarouContent.CROSS_FANG,
                new AbilityContext("actor", 150, Optional.of("target"), List.of(), state.powerSetId(), Map.of()), sink);
        assertEquals(new Ability.Activation.Rejected("ability_recharging"), early);
        assertInstanceOf(Ability.Activation.Scheduled.class, engine.activate(state, GarouContent.WHIRLWIND,
                new AbilityContext("actor", 150, Optional.of("target"), List.of(), state.powerSetId(), Map.of()), sink));
        assertInstanceOf(Ability.Activation.Scheduled.class, engine.activate(state, GarouContent.CROSS_FANG,
                new AbilityContext("actor", 100 + GarouContent.CROSS_FANG_COOLDOWN, Optional.of("target"), List.of(),
                        state.powerSetId(), Map.of()), sink));
    }

    @Test
    void aSaveThatStillSelectsARetiredFinisherFallsBackToAnAvailableTechnique() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        state.abilities().select(new Id("onepunchcrafts", "ability/garou_uppercut"));

        engine.ensureAvailableSelection(state);
        assertTrue(engine.isAvailable(state, state.abilities().selectedTechnique()));
    }

    @Test
    void normalGarouKeepsMartialArtsAndFormControlsButHidesCosmicPages() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);

        assertEquals(List.of(0, 1), engine.availablePages(state));
        List<Id> visible = engine.availablePages(state).stream()
                .flatMap(page -> engine.availableTechniques(state, page).stream()).toList();
        assertEquals(List.of(GarouContent.FLOWING_WATER, GarouContent.WHIRLWIND,
                GarouContent.CROSS_FANG, GarouContent.GOD_SLAYER, GarouContent.MONSTERIZATION,
                GarouContent.COSMIC_FEAR_MODE), visible,
                "4 martial techniques and 2 enabled form controls; unfinished techniques stay hidden");
        assertTrue(visible.stream().noneMatch(GarouContent.COSMIC_TECHNIQUES::contains));
        state.tags().add(GarouContent.TAG_ASCENDING);
        assertEquals(List.of(0, 1), engine.availablePages(state), "the cinematic alone must not unlock cosmic moves");
        assertFalse(engine.isAvailable(state, GarouContent.MONSTERIZATION));
        state.tags().remove(GarouContent.TAG_ASCENDING);
        state.tags().add(GarouContent.TAG_COSMIC);
        assertEquals(List.of(0, 1, 2), engine.availablePages(state));
        assertFalse(engine.isAvailable(state, GarouContent.MONSTERIZATION));
        for (Id technique : GarouContent.COSMIC_TECHNIQUES)
            assertEquals(!GarouContent.DEFERRED_TECHNIQUES.contains(technique), engine.isAvailable(state, technique));
    }

    @Test
    void theServerRejectsEveryLockedCosmicMoveBeforeItSchedulesAnyEffects() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        RecordingSink sink = new RecordingSink();
        for (Id technique : GarouContent.COSMIC_TECHNIQUES) {
            assertThrows(IllegalArgumentException.class, () -> engine.select(state, technique));
            assertInstanceOf(Ability.Activation.Rejected.class, engine.activate(state, technique, context(state), sink));
        }
        // Simulate a selection restored by an older save or stale client state.
        state.abilities().select(GarouContent.NUCLEAR_FISSION);
        assertFalse(engine.primaryAttack(state, context(state), sink));
        assertTrue(state.abilities().running().isEmpty());
        assertTrue(sink.emissions.isEmpty());
        assertTrue(sink.strikes.isEmpty());
    }

    @Test
    void leavingCosmicFormRepairsSelectionAndCannotSwapBackToALockedMove() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        state.tags().add(GarouContent.TAG_COSMIC);
        engine.select(state, GarouContent.NUCLEAR_FISSION);
        state.tags().remove(GarouContent.TAG_COSMIC);
        engine.tick(state, 12, new RecordingSink());
        assertEquals(GarouContent.FLOWING_WATER, state.abilities().selectedTechnique());
        assertEquals(0, state.abilities().selectedPage());
        assertEquals(GarouContent.FLOWING_WATER, engine.swapPrevious(state));
    }

    @Test
    void pageAndTechniqueCyclingSkipUnavailableCosmicSlotsInBothDirections() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        for (int direction : new int[]{1, -1}) {
            for (int i = 0; i < 10; i++) {
                engine.selectPage(state, direction);
                assertTrue(state.abilities().selectedPage() < 2);
                for (int slot = 0; slot < 10; slot++) {
                    Id selected = engine.selectRelative(state, direction);
                    assertFalse(GarouContent.COSMIC_TECHNIQUES.contains(selected));
                }
            }
        }
    }

    @Test
    void savedSelectionUsesTheCurrentCanonicalPageAfterPageReorganization() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        state.tags().add(GarouContent.TAG_COSMIC);
        state.abilities().restoreSelection(GarouContent.GRAVITY_KNUCKLE, GarouContent.FLOWING_WATER, 3);
        engine.tick(state, 12, new RecordingSink());
        assertEquals(GarouContent.GRAVITY_KNUCKLE, state.abilities().selectedTechnique());
        assertEquals(2, state.abilities().selectedPage());
    }

    @Test
    void selectionRepairPreservesAnAvailablePreviousTechnique() {
        PowerRegistries registries = new PowerRegistries();
        GarouContent.register(registries);
        registries.freeze();
        PowerEngine engine = new PowerEngine(registries);
        PowerState state = new PowerState();
        engine.assign(state, GarouContent.POWER_SET);
        state.tags().add(GarouContent.TAG_COSMIC);
        engine.select(state, GarouContent.WHIRLWIND);
        engine.select(state, GarouContent.NUCLEAR_FISSION);
        state.tags().remove(GarouContent.TAG_COSMIC);
        engine.tick(state, 12, new RecordingSink());
        assertEquals(GarouContent.FLOWING_WATER, state.abilities().selectedTechnique());
        assertEquals(GarouContent.WHIRLWIND, engine.swapPrevious(state));
    }

    private static AbilityContext context(PowerState state) {
        return new AbilityContext("actor", 10, Optional.of("target"), List.of(), state.powerSetId(), Map.of());
    }

    private static final class RecordingSink implements PowerEngine.ExecutionSink {
        private final List<Id> strikes = new ArrayList<>();
        private final List<AbilityBook.Emission> emissions = new ArrayList<>();
        @Override public void strike(Id strikeId, String targetId) { strikes.add(strikeId); }
        @Override public void timeline(AbilityBook.Emission emission) { emissions.add(emission); }
        @Override public void effect(EffectSpec.Operation operation) {}
    }
}
