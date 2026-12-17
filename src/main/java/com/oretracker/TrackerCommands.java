package com.oretracker;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Minimal client-only /oretracker commands restricted to actions the Block Search UI cannot do:
 * setting exact hex colors and saving/deleting named presets.
 */
public final class TrackerCommands {
    private TrackerCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext) {
        dispatcher.register(
                Commands.literal("oretracker")
                        .then(Commands.literal("color")
                                .then(Commands.argument("block", BlockStateArgument.block(buildContext))
                                        .then(Commands.literal("auto").executes(ctx -> {
                                            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(
                                                    BlockStateArgument.getBlock(ctx, "block").getState().getBlock()
                                            );
                                            OreTrackerMod.getConfig().setColorOverride(id, null);
                                            OreTrackerMod.onConfigChanged();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable("command.oretracker.color_auto", id.toString()),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        }))
                                        .then(Commands.argument("hex", StringArgumentType.word()).executes(ctx -> {
                                            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(
                                                    BlockStateArgument.getBlock(ctx, "block").getState().getBlock()
                                            );
                                            String rawHex = StringArgumentType.getString(ctx, "hex");
                                            Integer rgb = TrackerConfig.parseHexColor(rawHex);
                                            if (rgb == null) {
                                                ctx.getSource().sendFailure(
                                                        Component.translatable("command.oretracker.color_invalid", rawHex)
                                                );
                                                return 0;
                                            }
                                            OreTrackerMod.getConfig().setColorOverride(id, rgb);
                                            OreTrackerMod.onConfigChanged();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable(
                                                            "command.oretracker.color_set",
                                                            id.toString(),
                                                            TrackerConfig.formatHexColor(rgb)
                                                    ),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        }))))
                        .then(Commands.literal("preset")
                                .then(Commands.literal("save")
                                        .then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> {
                                            String name = StringArgumentType.getString(ctx, "name");
                                            OreTrackerMod.getConfig().savePreset(name);
                                            OreTrackerMod.onConfigChanged();
                                            String actual = OreTrackerMod.getConfig().getActivePreset();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable("command.oretracker.preset_saved", actual),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                                .then(Commands.literal("delete")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                        OreTrackerMod.getConfig().getPresetNames(), builder))
                                                .executes(ctx -> {
                                                    String name = StringArgumentType.getString(ctx, "name");
                                                    boolean deleted = OreTrackerMod.getConfig().deletePreset(name);
                                                    OreTrackerMod.onConfigChanged();
                                                    if (!deleted) {
                                                        ctx.getSource().sendFailure(
                                                                Component.translatable("command.oretracker.preset_delete_failed", name)
                                                        );
                                                        return 0;
                                                    }
                                                    ctx.getSource().sendSuccess(
                                                            () -> Component.translatable("command.oretracker.preset_deleted", name),
                                                            false
                                                    );
                                                    return Command.SINGLE_SUCCESS;
                                                }))))
        );
    }
}
