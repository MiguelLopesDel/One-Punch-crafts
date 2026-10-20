package com.onepunchcrafts.common.skills.saitama;

import com.onepunchcrafts.common.skills.Skill;
import com.onepunchcrafts.common.skills.SkillExecutionResult;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.awt.Color;

public class QuickBackStab implements Skill {

    @Override
    public SkillExecutionResult execute(Player player) {
        if (!(player.level() instanceof ServerLevel) || !(player instanceof ServerPlayer sender))
            return null;
        SaitamaPack saitamaPack = HelpUtility.verifyIsSaitamaAndGetCapability(sender).get();
        LivingEntity closestEntity=com.onepunchcrafts.minecraft.QuickBackstabTargeting.select(sender,300).orElse(null);
        if (closestEntity != null) {
            sender.teleportTo(closestEntity.getX(), closestEntity.getY(), closestEntity.getZ());
            saitamaPack.setCurrentSkill(1);
            sender.attack(closestEntity);
            saitamaPack.setCurrentSkill(5);
            HelpUtility.syncWithPlayer(sender, HelpUtility.getSkillData(sender));
//            if (closestEntity instanceof ServerPlayer target)
//                NetworkRegister.sendToPlayer(target, new SettingRenderPacket("quick_backstab"));
        }
        return null;
    }

    @Override
    public void renderName(int width, int height, Font font, GuiGraphics guiGraphics, int defaultReduce, int defaultAdd) {
        guiGraphics.drawString(font, Component.translatable("skill.saitama.quick_backstab"), width / 2 - defaultReduce, height / 2 + defaultAdd, Color.GREEN.getRGB(), false);
    }
}
