package com.onepunchcrafts.minecraft;

import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.runtime.combat.GarouCosmicSeriousInterceptor;
import com.onepunchcrafts.runtime.combat.GarouMonsterizationRules;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingHealEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Keeps Garou's millions of health working with the rest of Minecraft:
 * <ul>
 * <li>vanilla healing (a full hunger bar, regeneration, golden apples) restores the same share of his
 * life as it would a player's: scaled by his maximum health over a player's 20. Hunger is spent as
 * for any player, per heal, so a starving Garou stops healing like anyone;</li>
 * <li>the carapace from the second stage on, and the cosmic body, take a share off every blow, except
 * a blow already fixed as a share of his life (a Serious one against the cosmic form).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class GarouVitality {
    private static final java.util.Map<ServerPlayer, Long> LAST_HIT = new java.util.WeakHashMap<>();

    private GarouVitality() {}

    /**
     * A transformation's own regeneration (GarouMonsterizationRules.regeneration): a monster stage or
     * the cosmic form refills its whole life in a set time out of combat, food or no food. Set
     * directly, every quarter second, so the vanilla scaling below does not apply to it twice.
     */
    public static void tick(ServerPlayer player) {
        if (!garou(player) || !player.isAlive() || player.isSpectator() || player.tickCount % 5 != 0
                || player.getHealth() >= player.getMaxHealth() || GodSlayerHold.isHeld(player)) return;
        var tags = HelpUtility.getSkillData(player).getPowerState().tags();
        if (tags.contains(GarouContent.TAG_ASCENDING)) return;
        long now = player.serverLevel().getGameTime();
        boolean inCombat = now - LAST_HIT.getOrDefault(player, Long.MIN_VALUE / 2) <= GarouMonsterizationRules.COMBAT_TICKS;
        double perSecond = GarouMonsterizationRules.regeneration(GarouMonsterization.stage(player),
                tags.contains(GarouContent.TAG_COSMIC), inCombat);
        if (perSecond <= 0) return;
        double gained = perSecond * player.getMaxHealth() * 0.25;
        player.setHealth((float) Math.min(player.getMaxHealth(), player.getHealth() + gained));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hit(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getAmount() > 0 && garou(player))
            LAST_HIT.put(player, player.serverLevel().getGameTime());
    }

    private static boolean garou(ServerPlayer player) {
        return HelpUtility.getSkillData(player).getPowerState().powerSetId().equals(GarouContent.POWER_SET);
    }

    private static boolean cosmic(ServerPlayer player) {
        return HelpUtility.getSkillData(player).getPowerState().tags().contains(GarouContent.TAG_COSMIC);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void heal(LivingHealEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !garou(player) || !(event.getAmount() > 0)) return;
        event.setAmount((float) GarouMonsterizationRules.vanillaHeal(event.getAmount(), player.getMaxHealth()));
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void resist(LivingHurtEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !garou(player) || !(event.getAmount() > 0)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        var strike = event.getSource().getEntity() instanceof LivingEntity attacker
                ? MinecraftDamageAdapter.activeStrike(attacker, player) : null;
        if (strike != null && strike.tags().contains(GarouCosmicSeriousInterceptor.FIXED_SHARE)) return;
        double resistance = cosmic(player) ? GarouMonsterizationRules.COSMIC_RESISTANCE
                : GarouMonsterizationRules.resistance(GarouMonsterization.stage(player));
        if (resistance > 0) event.setAmount((float) (event.getAmount() * (1 - resistance)));
    }
}
