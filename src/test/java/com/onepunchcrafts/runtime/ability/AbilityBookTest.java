package com.onepunchcrafts.runtime.ability;

import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.ability.Timeline;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AbilityBookTest {
    @Test
    void emitsFromOneServerTickClockWithoutReconsultingSelection() {
        Id normal = Id.parse("onepunchcrafts:strike/normal_punch");
        Timeline timeline = Timeline.builder(Id.parse("onepunchcrafts:timeline/consecutive_normal"), 10)
                .at(2, new Timeline.Command.StrikeArea(normal, 5, 3))
                .at(4, new Timeline.Command.StrikeArea(normal, 5, 3))
                .build();
        AbilityBook book = new AbilityBook();
        book.start(timeline, 100, null, List.of(), java.util.Map.of());
        book.select(Id.parse("onepunchcrafts:ability/serious_punch"));

        List<AbilityBook.Emission> emissions = new ArrayList<>();
        book.tick(101, emissions::add);
        book.tick(104, emissions::add);

        assertEquals(2, emissions.size());
        assertEquals(normal, ((Timeline.Command.StrikeArea) emissions.get(0).step().command()).strikeId());
    }

    @Test
    void aCancelledTimelineFiresNothingMore() {
        Id strike = Id.parse("onepunchcrafts:strike/garou_god_slayer_storm");
        Id storm = Id.parse("onepunchcrafts:timeline/garou_god_slayer");
        Timeline timeline = Timeline.builder(storm, 10)
                .at(2, new Timeline.Command.StrikeArea(strike, 4, 2))
                .at(6, new Timeline.Command.StrikeArea(strike, 4, 2))
                .build();
        AbilityBook book = new AbilityBook();
        book.start(timeline, 100, null, List.of(), java.util.Map.of());
        List<AbilityBook.Emission> emissions = new ArrayList<>();
        book.tick(103, emissions::add);
        assertTrue(book.isRunning(storm));

        assertTrue(book.cancel(storm));
        book.tick(108, emissions::add);

        assertEquals(1, emissions.size());
        assertFalse(book.isRunning(storm));
        assertFalse(book.cancel(storm));
    }
}
