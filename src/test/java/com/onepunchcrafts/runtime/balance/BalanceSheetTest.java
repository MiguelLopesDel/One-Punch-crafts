package com.onepunchcrafts.runtime.balance;

import com.onepunchcrafts.content.BorosContent;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.content.SaitamaContent;
import com.onepunchcrafts.runtime.PowerRegistries;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BalanceSheetTest {
    private static PowerRegistries registries() {
        PowerRegistries registries = new PowerRegistries();
        SaitamaContent.register(registries);
        BorosContent.register(registries);
        GarouContent.register(registries);
        return registries;
    }

    @Test
    void thePublishedSheetMatchesTheCode() throws Exception {
        String committed = Files.readString(Path.of("src/test/resources/balance/balance-sheet.json"));
        assertEquals(BalanceSheet.json(BalanceSheet.build(registries())), committed,
                "the balance numbers changed: run python3 tools/balance-sheet/build.py");
    }

    @Test
    void everyRegisteredStrikeIsOnTheSheet() {
        PowerRegistries registries = registries();
        assertEquals(java.util.Set.of(), BalanceSheet.missingStrikes(registries, BalanceSheet.build(registries)));
    }

    @Test
    void theConsecutivePunchesCountEveryWave() {
        var barrage = BalanceSheet.build(registries()).attacks().stream()
                .filter(a -> a.strike().equals(SaitamaContent.NORMAL_BARRAGE_STRIKE.toString())).findFirst().orElseThrow();
        assertEquals(BalanceSheet.consecutivePunchWaves(), barrage.hits());
    }

    @Test
    void everyFormCanBeAttackedAndEveryAttackHasAnAttacker() {
        var sheet = BalanceSheet.build(registries());
        var ids = sheet.forms().stream().map(BalanceSheet.Form::id).toList();
        for (var attack : sheet.attacks()) {
            assertTrue(attack.perHit() > 0 && attack.hits() > 0, attack.technique());
            if (attack.forms() != null) assertTrue(ids.containsAll(attack.forms()), attack.technique());
        }
    }
}
