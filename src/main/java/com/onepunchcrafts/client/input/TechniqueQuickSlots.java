package com.onepunchcrafts.client.input;

import com.onepunchcrafts.api.Id;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Techniques bound to quick slots, each fired by one key without opening the wheel. Every power set keeps its
 * own slots (Saitama, Garou and Boros each have theirs), and a technique sits in one slot at a time.
 */
public final class TechniqueQuickSlots {
    public static final int COUNT = 4;

    private final Map<Id, Id[]> slots = new HashMap<>();

    /** The technique in this slot of the power set, or null when it is empty. */
    public Id get(Id powerSet, int slot) {
        Id[] bound = slots.get(powerSet);
        return bound == null || slot < 0 || slot >= COUNT ? null : bound[slot];
    }

    /** Which slot holds the technique, or -1. */
    public int slotOf(Id powerSet, Id technique) {
        Id[] bound = slots.get(powerSet);
        if (bound == null) return -1;
        for (int slot = 0; slot < COUNT; slot++) if (technique.equals(bound[slot])) return slot;
        return -1;
    }

    /**
     * Puts the technique in the slot, taking it out of any other. Binding a slot to the technique it already
     * holds empties it, so the same key both binds and unbinds.
     */
    public void assign(Id powerSet, int slot, Id technique) {
        if (slot < 0 || slot >= COUNT) throw new IllegalArgumentException("Invalid quick slot " + slot);
        Id[] bound = slots.computeIfAbsent(powerSet, ignored -> new Id[COUNT]);
        if (technique.equals(bound[slot])) { bound[slot] = null; return; }
        for (int other = 0; other < COUNT; other++) if (technique.equals(bound[other])) bound[other] = null;
        bound[slot] = technique;
    }

    /** One line per bound slot: {@code <power set>#<slot>=<technique>}. */
    public void write(Writer writer) throws IOException {
        Map<String, String> lines = new TreeMap<>();
        slots.forEach((powerSet, bound) -> {
            for (int slot = 0; slot < COUNT; slot++)
                if (bound[slot] != null) lines.put(powerSet + "#" + (slot + 1), bound[slot].toString());
        });
        for (var line : lines.entrySet()) writer.write(line.getKey() + "=" + line.getValue() + "\n");
    }

    /** Reads what {@link #write} wrote; a malformed line is skipped rather than losing the others. */
    public static TechniqueQuickSlots read(Reader reader) throws IOException {
        TechniqueQuickSlots result = new TechniqueQuickSlots();
        // Not java.util.Properties: it reads the ':' of an id as the end of the key.
        for (String line : new BufferedReader(reader).lines().toList()) {
            int equals = line.indexOf('='), hash = line.lastIndexOf('#', Math.max(0, equals));
            if (equals < 0 || hash < 0) continue;
            try {
                int slot = Integer.parseInt(line.substring(hash + 1, equals).trim()) - 1;
                if (slot < 0 || slot >= COUNT) continue;
                result.slots.computeIfAbsent(Id.parse(line.substring(0, hash).trim()), ignored -> new Id[COUNT])[slot] =
                        Id.parse(line.substring(equals + 1).trim());
            } catch (IllegalArgumentException malformed) {
                // NumberFormatException included
            }
        }
        return result;
    }
}
