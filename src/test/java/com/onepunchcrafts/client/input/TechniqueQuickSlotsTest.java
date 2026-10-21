package com.onepunchcrafts.client.input;

import com.onepunchcrafts.api.Id;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TechniqueQuickSlotsTest {
    private static final Id GAROU = Id.parse("onepunchcrafts:garou"), BOROS = Id.parse("onepunchcrafts:boros");
    private static final Id FANG = Id.parse("onepunchcrafts:garou/cross_fang"), WATER = Id.parse("onepunchcrafts:garou/flowing_water");

    @Test
    void aTechniqueMovesInsteadOfSittingInTwoSlots() {
        var slots = new TechniqueQuickSlots();
        slots.assign(GAROU, 0, FANG);
        slots.assign(GAROU, 2, FANG);
        assertNull(slots.get(GAROU, 0));
        assertEquals(FANG, slots.get(GAROU, 2));
        assertEquals(2, slots.slotOf(GAROU, FANG));
    }

    @Test
    void bindingTheSameTechniqueAgainEmptiesTheSlot() {
        var slots = new TechniqueQuickSlots();
        slots.assign(GAROU, 1, WATER);
        slots.assign(GAROU, 1, WATER);
        assertNull(slots.get(GAROU, 1));
    }

    @Test
    void eachPowerSetKeepsItsOwnSlots() {
        var slots = new TechniqueQuickSlots();
        slots.assign(GAROU, 0, FANG);
        assertNull(slots.get(BOROS, 0));
    }

    @Test
    void slotsSurviveASaveAndALoad() throws Exception {
        var slots = new TechniqueQuickSlots();
        slots.assign(GAROU, 0, FANG);
        slots.assign(GAROU, 3, WATER);
        var written = new StringWriter();
        slots.write(written);
        var read = TechniqueQuickSlots.read(new StringReader(written + "garbage line\nonepunchcrafts:garou#9=x:y\n"));
        assertEquals(FANG, read.get(GAROU, 0));
        assertEquals(WATER, read.get(GAROU, 3));
        assertNull(read.get(GAROU, 1));
    }
}
