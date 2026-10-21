package com.onepunchcrafts.compat.draconic;

import com.onepunchcrafts.compat.encounter.EncounterPlaybooks;

/** Draconic Evolution playbooks. Only loaded when Draconic Evolution is installed. */
public final class DraconicCompat {
    private DraconicCompat() {}

    public static void register() {
        EncounterPlaybooks.register(new ChaosGuardianPlaybook());
    }
}
