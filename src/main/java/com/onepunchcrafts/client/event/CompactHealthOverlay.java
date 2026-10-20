package com.onepunchcrafts.client.event;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Replaces Forge's unbounded heart rows before it reserves space for them. */
@Mod.EventBusSubscriber(modid = "onepunchcrafts", value = Dist.CLIENT)
public final class CompactHealthOverlay {
    private CompactHealthOverlay() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void renderCompactHealth(RenderGuiOverlayEvent.Pre event) {
        if (!event.getOverlay().id().equals(VanillaGuiOverlay.PLAYER_HEALTH.id())) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.gui instanceof ForgeGui gui) || minecraft.options.hideGui
                || !gui.shouldDrawSurvivalElements()
                || !(minecraft.getCameraEntity() instanceof Player player)) return;
        double maximum = player.getMaxHealth();
        double absorption = Math.max(0, player.getAbsorptionAmount());
        if (!Double.isFinite(maximum) || maximum <= 0 || maximum + absorption <= 40) return;

        event.setCanceled(true);
        gui.setupOverlayRenderState(true, false);
        var graphics = event.getGuiGraphics();
        int x = event.getWindow().getGuiScaledWidth() / 2 - 91;
        int y = event.getWindow().getGuiScaledHeight() - gui.leftHeight;
        double fraction = Mth.clamp(player.getHealth() / maximum, 0, 1);
        int color = fraction <= 0.2 ? 0xFFCB3848 : fraction <= 0.5 ? 0xFFD69A38 : 0xFF368A60;
        if (player.hasEffect(MobEffects.POISON)) color = 0xFF718F35;
        if (player.hasEffect(MobEffects.WITHER)) color = 0xFF705879;
        graphics.fill(x, y, x + 81, y + 10, 0xE0151920);
        graphics.fill(x + 1, y + 1, x + 1 + (int) Math.ceil(79 * fraction), y + 9, color);
        // Keep a living player's almost-empty bar distinct from a displayed zero.
        int percent = player.getHealth() > 0 ? Math.max(1, (int) Math.ceil(fraction * 100)) : 0;
        Component label = Component.translatable("hud.onepunchcrafts.health", percent);
        graphics.drawString(minecraft.font, label, x + (81 - minecraft.font.width(label)) / 2,
                y + 1, 0xFFFFFFFF, true);
        gui.leftHeight += 12;
        if (absorption > 0) {
            double shield = Mth.clamp(absorption / maximum, 0, 1);
            graphics.fill(x, y + 11, x + 81, y + 14, 0xE0151920);
            graphics.fill(x, y + 11, x + Math.max(1, (int) Math.ceil(81 * shield)), y + 14, 0xFFFFCC55);
            gui.leftHeight += 4;
        }
    }
}
