package com.onepunchcrafts.client.event;

import com.onepunchcrafts.common.skills.SkillPack;
import com.onepunchcrafts.common.skills.boros.BorosConfig;
import com.onepunchcrafts.common.skills.boros.BorosPack;
import com.onepunchcrafts.client.power.TechniquePresentation;
import com.onepunchcrafts.client.gui.TechniqueIconRenderer;
import com.onepunchcrafts.util.HelpUtility;
import com.onepunchcrafts.api.Id;
import com.onepunchcrafts.api.Technique;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.runtime.OnePunchRuntime;
import com.onepunchcrafts.runtime.state.PowerState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import static com.onepunchcrafts.OnePunchCrafts.ONE_PLAYER_CAPABILITY;

@Mod.EventBusSubscriber({Dist.CLIENT})
public class RenderGuiEventHandler {

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Pre event) {
        Minecraft instance = Minecraft.getInstance();
        LocalPlayer player = instance.player;
        if (player == null) return;

        final int width = event.getWindow().getGuiScaledWidth();
        final int height = event.getWindow().getGuiScaledHeight();
        GuiGraphics guiGraphics = event.getGuiGraphics();
        Font font = instance.font;

        PowerState state = HelpUtility.getSkillData(player).getPowerState();
        if (!state.powerSetId().equals(PowerState.NONE)) {
            renderTechnique(state, width, height, font, guiGraphics);
            if (state.powerSetId().equals(GarouContent.POWER_SET))
                renderGarouPower(state, width, font, guiGraphics);
            if (HelpUtility.getSkillData(player).getSkillPack() instanceof BorosPack boros)
                renderBorosEnergy(boros, width, height, font, guiGraphics);
            return;
        }
        SkillPack pack = HelpUtility.getSkillData(player).getSkillPack();
        pack.renderSkills(width, height, font, guiGraphics);

        if (pack instanceof BorosPack boros) {
            renderBorosEnergy(boros, width, height, font, guiGraphics);
        }
    }

    private static void renderTechnique(PowerState state, int width, int height, Font font, GuiGraphics graphics) {
        Id selected = state.abilities().selectedTechnique();
        if (selected == null) return;
        Technique technique;
        try { technique = OnePunchRuntime.REGISTRIES.techniques.require(selected); }
        catch (IllegalArgumentException ignored) { return; }

        Component name = TechniquePresentation.name(technique, state);
        var primary = TechniquePresentation.primary(technique);
        var active = TechniquePresentation.active(technique);
        int lines = 1 + (primary.isPresent() ? 1 : 0) + (active.isPresent() ? 1 : 0);
        int textWidth = font.width(name);
        if (primary.isPresent()) textWidth = Math.max(textWidth, font.width(primary.orElseThrow()));
        if (active.isPresent()) textWidth = Math.max(textWidth, font.width(active.orElseThrow()));

        int iconBox = 32;
        int contentWidth = iconBox + 6 + textWidth;
        int contentHeight = Math.max(iconBox, lines * (font.lineHeight + 1));
        int x = width / 2 - contentWidth / 2;
        int y = height / 2 + (int) (height * 0.21);

        Id icon = technique.presentation().icon();
        int frame = TechniquePresentation.disabledToggle(technique, state) ? 0xFFB94B4B : 0xFFF1B75E;
        graphics.fill(x - 1, y - 1, x + iconBox + 1, y + iconBox + 1, 0xD0000000);
        graphics.fill(x, y, x + iconBox, y + iconBox, frame);
        TechniqueIconRenderer.draw(graphics, icon, x + 2, y + 2, iconBox - 4);
        renderQuickSlots(state, width / 2, y - 22, font, graphics);
        int textX = x + iconBox + 6;
        int lineY = y + (contentHeight - lines * (font.lineHeight + 1)) / 2;
        graphics.drawString(font, name, textX, lineY, 0xFFFFD27A, true);
        lineY += font.lineHeight + 1;
        if (primary.isPresent()) {
            graphics.drawString(font, primary.orElseThrow(), textX, lineY, 0xFFFFFFFF, true);
            lineY += font.lineHeight + 1;
        }
        if (active.isPresent()) graphics.drawString(font, active.orElseThrow(), textX, lineY, 0xFFD8D8D8, true);
    }

    /** The bound quick slots, centred on the row above the technique box; nothing when none is bound. */
    private static void renderQuickSlots(PowerState state, int centerX, int y, Font font, GuiGraphics graphics) {
        var slots = com.onepunchcrafts.client.input.TechniqueQuickSlotStore.slots();
        int count = com.onepunchcrafts.client.input.TechniqueQuickSlots.COUNT, box = 18, gap = 4;
        boolean any = false;
        for (int slot = 0; slot < count; slot++) any |= slots.get(state.powerSetId(), slot) != null;
        if (!any) return;
        int x = centerX - (count * box + (count - 1) * gap) / 2;
        for (int slot = 0; slot < count; slot++, x += box + gap) {
            Id technique = slots.get(state.powerSetId(), slot);
            boolean available = OnePunchRuntime.POWERS.isAvailable(state, technique);
            int frame = technique == null ? 0x80303030 : technique.equals(state.abilities().selectedTechnique())
                    ? 0xFFF1B75E : available ? 0xFFE9E4D8 : 0xFF6A6A6A;
            graphics.fill(x - 1, y - 1, x + box + 1, y + box + 1, 0xD0000000);
            graphics.fill(x, y, x + box, y + box, frame);
            if (technique != null) {
                TechniqueIconRenderer.draw(graphics, OnePunchRuntime.REGISTRIES.techniques.require(technique)
                        .presentation().icon(), x + 1, y + 1, box - 2);
                // an unavailable technique (another form's) is dimmed
                if (!available) graphics.fill(x, y, x + box, y + box, 0x99000000);
            }
            graphics.drawString(font, String.valueOf(slot + 1), x + box - 5, y + box - 7, 0xFFFFFFFF, true);
        }
    }

    private static void renderBorosEnergy(BorosPack boros, int width, int height, Font font, GuiGraphics guiGraphics) {
        float energy = boros.getEnergy();
        float percentage = (energy / BorosConfig.MAX_ENERGY) * 100f;
        int color = percentage > 50 ? 0x00FF00
                : percentage > 20 ? 0xFFFF00
                : 0xFF0000;

        String[] formNames = {"Armadura", "Liberado", "Meteoric Burst"};
        String status = boros.getConfig().isExhausted() ? " §c§l[EXAUSTO]" : "";

        String text = String.format("Energia: %.1f%% | Forma: %s%s", percentage, formNames[boros.getCurrentForm()], status);

        int textWidth = font.width(text);
        int x = (width - textWidth) / 2;
        int y = 5;

        guiGraphics.fill(x - 2, y - 1, x + textWidth + 2, y + 10, 0x88000000);
        guiGraphics.drawString(font, Component.literal(text), x, y, color, false);
    }

    private static void renderGarouPower(PowerState state, int width, Font font, GuiGraphics graphics) {
        double maximum = state.resources().maximum(GarouContent.ENERGY);
        if (maximum <= 0) return;
        double percentage = Math.max(0, Math.min(100, state.resources().current(GarouContent.ENERGY) / maximum * 100.0));
        String formKey = state.tags().contains(GarouContent.TAG_COSMIC)
                ? "hud.onepunchcrafts.garou.form.cosmic"
                : state.tags().contains(GarouContent.TAG_MONSTER)
                ? "hud.onepunchcrafts.garou.form.monster" : "hud.onepunchcrafts.garou.form.base";
        Component text = state.tags().contains(GarouContent.TAG_COSMIC)
                ? Component.translatable("hud.onepunchcrafts.garou.power", String.format("%.0f", percentage), Component.translatable(formKey))
                : com.onepunchcrafts.client.render.MonsterGarouRenderer.statusText(net.minecraft.client.Minecraft.getInstance().player);
        int color = percentage > 50 ? 0xFFB77CFF : percentage > 20 ? 0xFFFFC65A : 0xFFFF5A70;
        int textWidth = font.width(text);
        int x = (width - textWidth) / 2;
        graphics.fill(x - 2, 4, x + textWidth + 2, 15, 0x88000000);
        graphics.drawString(font, text, x, 5, color, false);
    }
}
