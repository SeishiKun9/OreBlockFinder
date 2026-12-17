package com.oretracker;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.blocks.BlockStateArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

import java.util.stream.Collectors;

/**
 * Client-only /oretracker command for toggling highlight, switching modes, and managing custom blocks.
 */
public final class TrackerCommands {
    private TrackerCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext) {
        dispatcher.register(
                Commands.literal("oretracker")
                        .then(Commands.literal("toggle").executes(ctx -> {
                            OreTrackerMod.toggleHighlight();
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("mode").executes(ctx -> {
                            OreTrackerMod.switchMode();
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("gui").executes(ctx -> {
                            if (!OreTrackerMod.getConfig().canOpenBlockSearch()) {
                                ctx.getSource().sendFailure(
                                        Component.translatable("message.oretracker.block_search_requires_block_mode")
                                );
                                return 0;
                            }
                            OreTrackerMod.requestOpenPicker();
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("add")
                                .then(Commands.argument("block", BlockStateArgument.block(buildContext))
                                        .executes(ctx -> {
                                            var state = BlockStateArgument.getBlock(ctx, "block").getState();
                                            if (state.isAir()) {
                                                ctx.getSource().sendFailure(Component.translatable("command.oretracker.invalid_air"));
                                                return 0;
                                            }
                                            Block block = state.getBlock();
                                            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                                            OreTrackerMod.getConfig().addCustomBlock(id);
                                            OreTrackerMod.onConfigChanged();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable("command.oretracker.added", id.toString()),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("block", BlockStateArgument.block(buildContext))
                                        .executes(ctx -> {
                                            Block block = BlockStateArgument.getBlock(ctx, "block").getState().getBlock();
                                            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                                            boolean removed = OreTrackerMod.getConfig().removeCustomBlock(id);
                                            OreTrackerMod.onConfigChanged();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable(
                                                            removed ? "command.oretracker.removed" : "command.oretracker.not_found",
                                                            id.toString()
                                                    ),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("clear").executes(ctx -> {
                            OreTrackerMod.getConfig().clearCustomBlocks();
                            OreTrackerMod.onConfigChanged();
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable("command.oretracker.cleared"),
                                    false
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("list").executes(ctx -> {
                            TrackerConfig config = OreTrackerMod.getConfig();
                            String blocks = config.getCustomBlocks().isEmpty()
                                    ? "(none)"
                                    : config.getCustomBlocks().stream()
                                            .map(ResourceLocation::toString)
                                            .collect(Collectors.joining(", "));
                            String modeLabel = config.getMode() == TrackerConfig.Mode.ORE_TRACKING
                                    ? "Ore Tracking"
                                    : "Block Tracking";
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable(
                                            "command.oretracker.list",
                                            OreTrackerMod.isHighlightActive() ? "ON" : "OFF",
                                            modeLabel,
                                            config.getScanRadius(),
                                            blocks
                                    ),
                                    false
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("radius")
                                .then(Commands.argument("blocks", IntegerArgumentType.integer(TrackerConfig.MIN_RADIUS, TrackerConfig.MAX_RADIUS))
                                        .executes(ctx -> {
                                            int radius = IntegerArgumentType.getInteger(ctx, "blocks");
                                            OreTrackerMod.getConfig().setScanRadius(radius);
                                            OreTrackerMod.onConfigChanged();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable("command.oretracker.radius", radius),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
        );
    }
}
