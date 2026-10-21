package com.onepunchcrafts.compat.mowzie;

import com.onepunchcrafts.compat.encounter.EncounterPlaybooks;

/** Mowzie's Mobs playbooks. Only loaded when Mowzie's Mobs is installed. */
public final class MowzieCompat {
    private MowzieCompat() {}

    public static void register() {
        EncounterPlaybooks.register(new WroughtnautPlaybook());
    }
}
