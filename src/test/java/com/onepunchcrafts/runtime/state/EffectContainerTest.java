package com.onepunchcrafts.runtime.state;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.effect.EffectSpec;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectContainerTest {
    @Test
    void expiresDirectlyAndEmitsItsOwnConsequence() {
        Id explosion = Id.parse("onepunchcrafts:cue/delayed_explosion");
        EffectSpec spec = new EffectSpec(Id.parse("onepunchcrafts:effect/punched"), 4, 0,
                EffectSpec.StackPolicy.REFRESH, List.of(), List.of(),
                List.of(new EffectSpec.Operation.Cue(explosion)));
        EffectContainer effects = new EffectContainer();
        List<EffectSpec.Operation> emitted = new ArrayList<>();

        effects.apply(spec, 20, emitted::add);
        effects.tick(23, emitted::add);
        effects.tick(24, emitted::add);

        assertEquals(List.of(new EffectSpec.Operation.Cue(explosion)), emitted);
        assertEquals(0, effects.count(spec.id()));
    }

    @Test
    void zeroDurationEffectPersistsUntilExplicitlyRemoved() {
        Id cosmic = Id.parse("onepunchcrafts:effect/cosmic");
        Id form = Id.parse("onepunchcrafts:form/cosmic");
        EffectSpec spec = new EffectSpec(cosmic, 0, 0, EffectSpec.StackPolicy.REFRESH,
                List.of(new EffectSpec.Operation.AddTag(form)), List.of(),
                List.of(new EffectSpec.Operation.RemoveTag(form)));
        EffectContainer effects = new EffectContainer();
        List<EffectSpec.Operation> emitted = new ArrayList<>();

        effects.apply(spec, 20, emitted::add);
        effects.tick(20_000_000, emitted::add);
        assertEquals(1, effects.count(cosmic));
        assertTrue(effects.remove(cosmic, emitted::add));
        assertEquals(0, effects.count(cosmic));
        assertEquals(new EffectSpec.Operation.RemoveTag(form), emitted.get(emitted.size() - 1));
    }
}
