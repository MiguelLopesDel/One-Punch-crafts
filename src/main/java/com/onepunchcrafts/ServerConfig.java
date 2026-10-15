package com.onepunchcrafts;

import net.minecraftforge.common.ForgeConfigSpec;

/** Server-side settings: they shape the world, so the server decides them. */
public final class ServerConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    static {
        BUILDER.push("nuclear_fission");
    }

    public static final ForgeConfigSpec.IntValue NUCLEAR_CRATER_RADIUS = BUILDER
            .comment("Radius, in blocks, of the crater the Nuclear Fission Fist digs (0 leaves the terrain alone).",
                    "The blast's reach on creatures and its look scale with it. Nothing is dug when the",
                    "mobGriefing game rule is off.")
            .defineInRange("craterRadius", 200, 0, 1024);

    public static final ForgeConfigSpec.IntValue NUCLEAR_CARVE_BUDGET_MS = BUILDER
            .comment("How many milliseconds of each server tick the crater may spend digging. The crater opens",
                    "from the centre outward over as many ticks as it needs.")
            .defineInRange("carveBudgetMs", 12, 1, 45);

    static {
        BUILDER.pop();
    }

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private ServerConfig() {}
}
