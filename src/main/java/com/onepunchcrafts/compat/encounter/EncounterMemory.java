package com.onepunchcrafts.compat.encounter;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What one NPC remembers of its fight with one boss: when it began, what it has already said, and whatever
 * the playbook needs to keep from one decision to the next.
 */
public final class EncounterMemory {
    public final UUID boss;
    public final long startedAt;
    private final Set<String> said = new HashSet<>();
    /** Scratch state for the playbook. */
    public final Map<String, Object> notes = new HashMap<>();

    public EncounterMemory(UUID boss, long startedAt) {
        this.boss = boss;
        this.startedAt = startedAt;
    }

    /** True the first time only: a line is said once per fight. */
    public boolean sayOnce(String key) {
        return said.add(key);
    }

    @SuppressWarnings("unchecked")
    public <T> T note(String key, java.util.function.Supplier<T> initial) {
        return (T) notes.computeIfAbsent(key, ignored -> initial.get());
    }
}
