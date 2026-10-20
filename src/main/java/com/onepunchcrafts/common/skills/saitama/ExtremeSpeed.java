package com.onepunchcrafts.common.skills.saitama;

import com.onepunchcrafts.common.skills.SkillExecutionResult;
import com.onepunchcrafts.common.skills.SkillPassive;
import com.onepunchcrafts.network.NetworkRegister;
import com.onepunchcrafts.network.packet.PlayerSyncPacket;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.awt.*;

public class ExtremeSpeed implements SkillPassive {

    @Override
    public SkillExecutionResult execute(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            HelpUtility.verifyIsSaitamaAndGetCapability(serverPlayer).ifPresent(sai -> {
                sai.setExtremeSpeedActive(!sai.isExtremeSpeedActive());
                NetworkRegister.sendToPlayer(serverPlayer, new PlayerSyncPacket(sai));
            });
        }
        return SkillExecutionResult.CONTINUE;
    }

    @Override
    public void renderName(int width, int height, Font font, GuiGraphics guiGraphics, int defaultReduce, int defaultAdd) {
        HelpUtility.verifyIsSaitamaAndGetCapability(Minecraft.getInstance().player).ifPresent(sai -> guiGraphics.drawString(font, Component.translatable("skill.saitama.extreme_speed"), width / 2 - defaultReduce, height / 2 + defaultAdd, sai.isExtremeSpeedActive() ? Color.GREEN.getRGB() : Color.RED.getRGB(), false));
    }

    @Override
    public void tick(Player player) {
        // Input and terrain preparation are owned by SaitamaClientSystem / SaitamaExtremeSpeedSystem.
    }
}
