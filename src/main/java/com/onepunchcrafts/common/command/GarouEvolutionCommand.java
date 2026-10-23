package com.onepunchcrafts.common.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.onepunchcrafts.content.GarouContent;
import com.onepunchcrafts.minecraft.GarouMonsterization;
import com.onepunchcrafts.util.HelpUtility;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Administrative unlock of physical evolution, independent from the cosmic form. */
public final class GarouEvolutionCommand {
    private GarouEvolutionCommand() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("oneutil").requires(source -> source.hasPermission(2))
                .then(Commands.literal("garou")
                        .then(Commands.literal("monsterization")
                                .then(Commands.literal("unlock")
                                        .executes(ctx -> unlock(ctx.getSource(), ctx.getSource().getPlayerOrException(), 4))
                                        .then(Commands.argument("stage", IntegerArgumentType.integer(1, 4))
                                                .executes(ctx -> unlock(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                                        IntegerArgumentType.getInteger(ctx, "stage")))
                                                .then(Commands.argument("target", EntityArgument.player())
                                                        .executes(ctx -> unlock(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"),
                                                                IntegerArgumentType.getInteger(ctx, "stage"))))))
                                .then(Commands.literal("set")
                                        .then(Commands.argument("stage", IntegerArgumentType.integer(0, 4))
                                                .executes(ctx -> set(ctx.getSource(), ctx.getSource().getPlayerOrException(),
                                                        IntegerArgumentType.getInteger(ctx, "stage")))
                                                .then(Commands.argument("target", EntityArgument.player())
                                                        .executes(ctx -> set(ctx.getSource(), EntityArgument.getPlayer(ctx, "target"),
                                                                IntegerArgumentType.getInteger(ctx, "stage")))))))));
    }

    /** Sets the exact stage, down to human (0): unlock only ever raises it. */
    private static int set(CommandSourceStack source, ServerPlayer target, int stage) {
        if (!HelpUtility.getSkillData(target).getPowerState().powerSetId().equals(GarouContent.POWER_SET)) {
            source.sendFailure(Component.translatable("command.onepunchcrafts.garou.monsterization.requires_garou"));
            return 0;
        }
        GarouMonsterization.set(target, stage);
        source.sendSuccess(() -> Component.translatable("command.onepunchcrafts.garou.monsterization.set",
                target.getDisplayName(), Component.translatable("hud.onepunchcrafts.garou.monster.stage." + stage)), true);
        return 1;
    }

    private static int unlock(CommandSourceStack source, ServerPlayer target, int stage) {
        if (!HelpUtility.getSkillData(target).getPowerState().powerSetId().equals(GarouContent.POWER_SET)) {
            source.sendFailure(Component.translatable("command.onepunchcrafts.garou.monsterization.requires_garou"));
            return 0;
        }
        GarouMonsterization.unlock(target, stage);
        source.sendSuccess(() -> Component.translatable("command.onepunchcrafts.garou.monsterization.unlocked",
                target.getDisplayName(), Component.translatable("hud.onepunchcrafts.garou.monster.stage." + GarouMonsterization.stage(target))), true);
        return 1;
    }
}
