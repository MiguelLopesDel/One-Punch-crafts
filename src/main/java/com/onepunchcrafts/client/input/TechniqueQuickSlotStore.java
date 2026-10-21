package com.onepunchcrafts.client.input;

import com.onepunchcrafts.OnePunchCrafts;
import com.onepunchcrafts.api.Id;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** The player's quick slots, kept on this computer (config/onepunchcrafts-quickslots.txt) for every world. */
public final class TechniqueQuickSlotStore {
    private static TechniqueQuickSlots slots;

    private TechniqueQuickSlotStore() {}

    private static Path file() { return FMLPaths.CONFIGDIR.get().resolve("onepunchcrafts-quickslots.txt"); }

    public static TechniqueQuickSlots slots() {
        if (slots == null) {
            slots = new TechniqueQuickSlots();
            if (Files.exists(file())) {
                try (var reader = Files.newBufferedReader(file())) {
                    slots = TechniqueQuickSlots.read(reader);
                } catch (IOException | RuntimeException failed) {
                    OnePunchCrafts.LOGGER.warn("[onepunchcrafts] Could not read the quick slots; starting empty.", failed);
                }
            }
        }
        return slots;
    }

    public static void assign(Id powerSet, int slot, Id technique) {
        slots().assign(powerSet, slot, technique);
        try (var writer = Files.newBufferedWriter(file())) {
            slots.write(writer);
        } catch (IOException failed) {
            OnePunchCrafts.LOGGER.warn("[onepunchcrafts] Could not save the quick slots.", failed);
        }
    }
}
