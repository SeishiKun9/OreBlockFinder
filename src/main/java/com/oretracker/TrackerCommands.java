package com.oretracker;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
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
                        .then(Commands.literal("hud").executes(ctx -> {
                            boolean enabled = OreTrackerMod.getConfig().toggleHud();
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable(
                                            enabled ? "command.oretracker.hud_on" : "command.oretracker.hud_off"
                                    ),
                                    false
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("tracers").executes(ctx -> {
                            boolean enabled = OreTrackerMod.getConfig().toggleTracers();
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable(
                                            enabled ? "command.oretracker.tracers_on" : "command.oretracker.tracers_off"
                                    ),
                                    false
                            );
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
                                            config.getActivePreset(),
                                            config.getScanRadius(),
                                            config.getOreBlacklist().size(),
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
                        .then(Commands.literal("ignore")
                                .then(Commands.argument("block", BlockStateArgument.block(buildContext))
                                        .executes(ctx -> {
                                            var state = BlockStateArgument.getBlock(ctx, "block").getState();
                                            if (state.isAir()) {
                                                ctx.getSource().sendFailure(Component.translatable("command.oretracker.invalid_air"));
                                                return 0;
                                            }
                                            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
                                            OreTrackerMod.getConfig().blacklistOre(id);
                                            OreTrackerMod.onConfigChanged();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable("command.oretracker.ore_ignored", id.toString()),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("unignore")
                                .then(Commands.argument("block", BlockStateArgument.block(buildContext))
                                        .executes(ctx -> {
                                            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(
                                                    BlockStateArgument.getBlock(ctx, "block").getState().getBlock()
                                            );
                                            boolean removed = OreTrackerMod.getConfig().unblacklistOre(id);
                                            OreTrackerMod.onConfigChanged();
                                            ctx.getSource().sendSuccess(
                                                    () -> Component.translatable(
                                                            removed ? "command.oretracker.ore_unignored" : "command.oretracker.ore_not_ignored",
                                                            id.toString()
                                                    ),
                                                    false
                                            );
                                            return Command.SINGLE_SUCCESS;
                                        })))
                        .then(Commands.literal("ignoreclear").executes(ctx -> {
                            OreTrackerMod.getConfig().clearOreBlacklist();
                            OreTrackerMod.onConfigChanged();
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable("command.oretracker.ore_ignore_cleared"),
                                    false
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("ignorelist").executes(ctx -> {
                            var hidden = OreTrackerMod.getConfig().getOreBlacklist();
                            String list = hidden.isEmpty()
                                    ? "(none)"
                                    : hidden.stream().map(ResourceLocation::toString).collect(Collectors.joining(", "));
                            ctx.getSource().sendSuccess(
                                    () -> Component.translatable("command.oretracker.ore_ignore_list", list),
                                    false
                            );
                            return Command.SINGLE_SUCCESS;
                        }))
                        .then(Commands.literal("preset")
                                .then(Commands.literal("list").executes(ctx -> {
                                    TrackerConfig config = OreTrackerMod.getConfig();
                                    String names = String.join(", ", config.getPresetNames());
                                    ctx.getSource().sendSuccess(
                                            () -> Component.translatable(
                                                    "command.oretracker.preset_list",
                                                    config.getActivePreset(),
                                                    names
                                            ),
                                            false
                                    );
                                    return Command.SINGLE_SUCCESS;
                                }))
                                .then(Commands.literal("use")
                                        .then(Commands.argument("name", StringArgumentType.word())
                                                .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(
                                                        OreTrackerMod.getConfig().getPresetNames(), builder))
                                                .executes(ctx -> {
                                                    String name = StringArgumentType.getString(ctx, "name");
                                                    if (!OreTrackerMod.getConfig().selectPreset(name)) {
                                                        ctx.getSource().sendFailure(
                                                                Component.translatable("command.oretracker.preset_not_found", name)
                                                        );
                                                        return 0;
                                                    }
                                                    OreTrackerMod.onConfigChanged();
                                                    String actual = OreTrackerMod.getConfig().getActivePreset();
                                                    ctx.getSource().sendSuccess(
                                                            () -> Component.translatable("command.oretracker.preset_used", actual),
                                                            false
                                                    );
                                                    return Command.SINGLE_SUCCESS;
                                                })))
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
