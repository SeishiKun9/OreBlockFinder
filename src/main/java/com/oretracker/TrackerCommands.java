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
 * Client-only /oretracker command for quick ore/block toggling and block selection from chat.
 */
public final class TrackerCommands {
    private TrackerCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext buildContext) {
        dispatcher.register(
                Commands.literal("oretracker")
                        .then(Commands.literal("ores").executes(ctx -> {
                            OreTrackerMod.toggleOresActive();
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("blocks").executes(ctx -> {
                            OreTrackerMod.toggleBlocksActive();
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("gui").executes(ctx -> {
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
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable(
                                            "command.oretracker.list",
                                            OreTrackerMod.isOresActive() ? "ON" : "OFF",
                                            OreTrackerMod.isBlocksActive() ? "ON" : "OFF",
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
