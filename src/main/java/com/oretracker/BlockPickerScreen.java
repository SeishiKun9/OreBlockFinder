package com.oretracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.fml.ModList;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Searchable list of every registered block (vanilla + all installed mods).
 * Search by specific block name/ID, or mention a mod name/ID (or @mod) to list all blocks in that mod.
 */
public final class BlockPickerScreen extends Screen {
    private static final int[] RADIUS_PRESETS = {16, 24, 32, 48, 64};

    private final Screen parent;
    private final List<BlockEntryData> allBlocks = new ArrayList<>();
    private EditBox searchBox;
    private BlockListWidget blockList;
    private Button blocksToggleButton;
    private Button radiusButton;
    private Button clearButton;
    private Button filterButton;
    private Button presetButton;
    private boolean selectedOnly = false;
    private boolean oreFilterTab = false;
    private int shownCount = 0;

    public BlockPickerScreen(Screen parent) {
        super(Component.translatable("screen.oretracker.title"));
        this.parent = parent;
        loadAllBlocks();
    }

    private void loadAllBlocks() {
        allBlocks.clear();
        Map<String, String> modNameCache = new HashMap<>();

        for (Block block : BuiltInRegistries.BLOCK) {
            if (block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            String modId = id.getNamespace();
            String modName = modNameCache.computeIfAbsent(modId, BlockPickerScreen::resolveModDisplayName);
            String displayName = block.getName().getString();
            Item item = resolveDisplayItem(block);
            ItemStack iconStack = item != Items.AIR ? new ItemStack(item) : ItemStack.EMPTY;
            allBlocks.add(new BlockEntryData(
                    block,
                    iconStack,
                    id,
                    displayName,
                    modId,
                    modName,
                    displayName.toLowerCase(Locale.ROOT),
                    modId.toLowerCase(Locale.ROOT),
                    modName.toLowerCase(Locale.ROOT),
                    id.toString().toLowerCase(Locale.ROOT)
            ));
        }
        allBlocks.sort(Comparator.comparing(e -> e.displayName, String.CASE_INSENSITIVE_ORDER));
    }

    public static Item resolveDisplayItem(Block block) {
        if (block == null) {
            return Items.AIR;
        }
        Item item = block.asItem();
        if (item != Items.AIR) {
            return item;
        }
        if (block instanceof LiquidBlock liquid && liquid.fluid != null) {
            Item bucket = liquid.fluid.getBucket();
            if (bucket != null && bucket != Items.AIR) {
                return bucket;
            }
        }
        return Items.AIR;
    }

    private static String resolveModDisplayName(String modId) {
        if ("minecraft".equals(modId)) {
            return "Minecraft";
        }
        return ModList.get()
                .getModContainerById(modId)
                .map(c -> c.getModInfo().getDisplayName())
                .orElse(modId);
    }

    /**
     * Matches either a specific block (by display name or registry ID) or a mod (by display name or mod ID).
     * Prefixing with '@' restricts matching strictly to the mod name / mod ID.
     */
    public static boolean matchesQuery(String rawQuery, String displayNameLower, String modIdLower,
                                       String modNameLower, String fullIdLower) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return true;
        }
        String trimmed = rawQuery.trim().toLowerCase(Locale.ROOT);
        boolean modOnly = trimmed.startsWith("@");
        if (modOnly) {
            trimmed = trimmed.substring(1).trim();
            if (trimmed.isEmpty()) {
                return true;
            }
        }

        String[] tokens = trimmed.split("\\s+");
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            boolean matchesMod = modIdLower.contains(token) || modNameLower.contains(token);
            if (modOnly) {
                if (!matchesMod) {
                    return false;
                }
            } else {
                boolean matchesBlock = displayNameLower.contains(token) || fullIdLower.contains(token);
                if (!matchesMod && !matchesBlock) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    protected void init() {
        TrackerConfig config = OreTrackerMod.getConfig();
        int listWidth = Math.min(380, this.width - 36);
        int left = (this.width - listWidth) / 2;

        String prevQuery = searchBox != null ? searchBox.getValue() : "";
        searchBox = new EditBox(this.font, left, 24, listWidth, 20, Component.translatable("screen.oretracker.search"));
        searchBox.setHint(Component.translatable("screen.oretracker.search_hint"));
        searchBox.setMaxLength(100);
        searchBox.setValue(prevQuery);
        searchBox.setResponder(this::rebuildList);
        addRenderableWidget(searchBox);

        int gap = 4;
        int rowY = 48;
        int btnWidth = (listWidth - gap * 3) / 4;

        blocksToggleButton = Button.builder(highlightButtonLabel(), btn -> {
            OreTrackerMod.toggleHighlight();
            btn.setMessage(highlightButtonLabel());
        }).bounds(left, rowY, btnWidth, 20).build();
        addRenderableWidget(blocksToggleButton);

        radiusButton = Button.builder(radiusButtonLabel(config), btn -> {
            int next = nextRadiusPreset(config.getScanRadius());
            config.setScanRadius(next);
            OreTrackerMod.onConfigChanged();
            btn.setMessage(radiusButtonLabel(config));
        }).bounds(left + (btnWidth + gap), rowY, btnWidth, 20).build();
        addRenderableWidget(radiusButton);

        Block lookedAtBlock = getLookedAtBlock();
        ResourceLocation lookedAtId = lookedAtBlock != null ? BuiltInRegistries.BLOCK.getKey(lookedAtBlock) : null;
        Button pickTargetButton = Button.builder(
                Component.translatable("screen.oretracker.pick_target"),
                btn -> {
                    if (lookedAtId != null) {
                        if (oreFilterTab) {
                            config.toggleOreBlacklist(lookedAtId);
                        } else {
                            config.toggleCustomBlock(lookedAtId);
                            if (presetButton != null) {
                                presetButton.setMessage(presetButtonLabel(config));
                            }
                        }
                        OreTrackerMod.onConfigChanged();
                        rebuildList(searchBox.getValue());
                        clearButton.active = hasActiveItemsInTab(config);
                    }
                }
        ).bounds(left + (btnWidth + gap) * 2, rowY, btnWidth, 20).build();
        pickTargetButton.active = lookedAtId != null;
        if (lookedAtBlock != null && lookedAtId != null) {
            pickTargetButton.setTooltip(Tooltip.create(Component.translatable(
                    "screen.oretracker.pick_target_tooltip",
                    lookedAtBlock.getName().getString(),
                    lookedAtId.toString()
            )));
        }
        addRenderableWidget(pickTargetButton);

        clearButton = Button.builder(
                Component.translatable("screen.oretracker.clear"),
                btn -> {
                    if (oreFilterTab) {
                        config.clearOreBlacklist();
                    } else {
                        config.clearCustomBlocks();
                        if (presetButton != null) {
                            presetButton.setMessage(presetButtonLabel(config));
                        }
                    }
                    OreTrackerMod.onConfigChanged();
                    rebuildList(searchBox.getValue());
                    btn.active = false;
                }
        ).bounds(left + (btnWidth + gap) * 3, rowY, listWidth - (btnWidth + gap) * 3, 20).build();
        clearButton.active = hasActiveItemsInTab(config);
        addRenderableWidget(clearButton);

        int row2Y = 70;
        int r2BtnW = (listWidth - gap * 3) / 4;
        addRenderableWidget(Button.builder(tabButtonLabel(), btn -> {
            oreFilterTab = !oreFilterTab;
            btn.setMessage(tabButtonLabel());
            filterButton.setMessage(filterButtonLabel());
            clearButton.active = hasActiveItemsInTab(config);
            if (presetButton != null) {
                presetButton.active = !oreFilterTab;
            }
            rebuildList(searchBox.getValue());
        }).bounds(left, row2Y, r2BtnW, 20).build());

        filterButton = Button.builder(filterButtonLabel(), btn -> {
            selectedOnly = !selectedOnly;
            btn.setMessage(filterButtonLabel());
            rebuildList(searchBox.getValue());
        }).bounds(left + (r2BtnW + gap), row2Y, r2BtnW, 20).build();
        addRenderableWidget(filterButton);

        addRenderableWidget(Button.builder(hudButtonLabel(config), btn -> {
            config.toggleHud();
            btn.setMessage(hudButtonLabel(config));
        }).bounds(left + (r2BtnW + gap) * 2, row2Y, r2BtnW, 20).build());

        addRenderableWidget(Button.builder(tracersButtonLabel(config), btn -> {
            config.toggleTracers();
            btn.setMessage(tracersButtonLabel(config));
        }).bounds(left + (r2BtnW + gap) * 3, row2Y, listWidth - (r2BtnW + gap) * 3, 20).build());

        int row3Y = 92;
        presetButton = Button.builder(presetButtonLabel(config), btn -> {
            config.cyclePreset();
            OreTrackerMod.onConfigChanged();
            btn.setMessage(presetButtonLabel(config));
            clearButton.active = hasActiveItemsInTab(config);
            rebuildList(searchBox.getValue());
        }).bounds(left, row3Y, listWidth, 20).build();
        presetButton.active = !oreFilterTab;
        presetButton.setTooltip(Tooltip.create(Component.translatable("screen.oretracker.preset_tooltip")));
        addRenderableWidget(presetButton);

        int listTop = 116;
        int listBottom = this.height - 32;
        int listHeight = Math.max(28, listBottom - listTop);
        blockList = new BlockListWidget(this.minecraft, this.width, listHeight, listTop, 28, listWidth);
        addRenderableWidget(blockList);

        addRenderableWidget(Button.builder(
                Component.translatable("gui.done"),
                btn -> onClose()
        ).bounds(this.width / 2 - 75, this.height - 26, 150, 20).build());

        rebuildList(prevQuery);
        setInitialFocus(searchBox);
    }

    private void rebuildList(String query) {
        if (blockList == null) {
            return;
        }
        TrackerConfig config = OreTrackerMod.getConfig();

        List<BlockEntryData> selected = new ArrayList<>();
        List<BlockEntryData> others = new ArrayList<>();

        for (BlockEntryData entry : allBlocks) {
            if (oreFilterTab && !config.isOreBlock(entry.block.defaultBlockState())) {
                continue;
            }
            boolean isMarked = oreFilterTab ? config.isOreBlacklisted(entry.id) : config.isCustomBlock(entry.id);
            boolean queryMatched = matchesQuery(
                    query, entry.displayNameLower, entry.modIdLower, entry.modNameLower, entry.fullIdLower
            );
            if (!shouldIncludeEntry(selectedOnly, isMarked, queryMatched)) {
                continue;
            }
            if (isMarked) {
                selected.add(entry);
            } else {
                others.add(entry);
            }
        }

        this.shownCount = selected.size() + others.size();
        blockList.replaceEntries(selected, others);
    }

    public static boolean shouldIncludeEntry(boolean selectedOnly, boolean isSelected, boolean queryMatched) {
        return queryMatched && (!selectedOnly || isSelected);
    }

    private boolean hasActiveItemsInTab(TrackerConfig config) {
        return oreFilterTab ? !config.getOreBlacklist().isEmpty() : !config.getCustomBlocks().isEmpty();
    }

    private static Component hudButtonLabel(TrackerConfig config) {
        return Component.translatable(
                config.isHudEnabled() ? "screen.oretracker.hud_on" : "screen.oretracker.hud_off"
        );
    }

    private static Component tracersButtonLabel(TrackerConfig config) {
        return Component.translatable(
                config.isTracersEnabled() ? "screen.oretracker.tracers_on" : "screen.oretracker.tracers_off"
        );
    }

    private static Component presetButtonLabel(TrackerConfig config) {
        return Component.translatable(
                "screen.oretracker.preset",
                config.getActivePreset(),
                config.getCustomBlocks().size()
        );
    }

    private Component tabButtonLabel() {
        return Component.translatable(
                oreFilterTab ? "screen.oretracker.tab_ore_filter" : "screen.oretracker.tab_blocks"
        );
    }

    private Component filterButtonLabel() {
        if (oreFilterTab) {
            return Component.translatable(
                    selectedOnly ? "screen.oretracker.filter_hidden_ores" : "screen.oretracker.filter_all_ores"
            );
        }
        return Component.translatable(
                selectedOnly ? "screen.oretracker.filter_selected" : "screen.oretracker.filter_all"
        );
    }

    private String ellipsize(String text, int maxWidth) {
        if (maxWidth <= 0 || this.font.width(text) <= maxWidth) {
            return text;
        }
        String ellipsis = "...";
        int ellipsisWidth = this.font.width(ellipsis);
        if (maxWidth <= ellipsisWidth) {
            return ellipsis;
        }
        return this.font.plainSubstrByWidth(text, maxWidth - ellipsisWidth) + ellipsis;
    }

    private static Component highlightButtonLabel() {
        return Component.translatable(
                OreTrackerMod.isHighlightActive() ? "screen.oretracker.highlight_on" : "screen.oretracker.highlight_off"
        );
    }

    private static Component radiusButtonLabel(TrackerConfig config) {
        return Component.translatable("screen.oretracker.radius", config.getScanRadius());
    }

    private static int nextRadiusPreset(int current) {
        for (int preset : RADIUS_PRESETS) {
            if (preset > current) {
                return preset;
            }
        }
        return RADIUS_PRESETS[0];
    }

    private Block getLookedAtBlock() {
        Minecraft mc = this.minecraft;
        if (mc == null || mc.level == null || !(mc.hitResult instanceof BlockHitResult bhr)) {
            return null;
        }
        if (bhr.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        var state = mc.level.getBlockState(bhr.getBlockPos());
        return state.isAir() ? null : state.getBlock();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        TrackerConfig config = OreTrackerMod.getConfig();
        Component header = oreFilterTab
                ? Component.translatable("screen.oretracker.header_ores", config.getOreBlacklist().size(), shownCount)
                : Component.translatable("screen.oretracker.header", config.getCustomBlocks().size(), shownCount);
        graphics.drawCenteredString(this.font, header, this.width / 2, 8, 0xFFFFFF);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record BlockEntryData(
            Block block,
            ItemStack iconStack,
            ResourceLocation id,
            String displayName,
            String modId,
            String modName,
            String displayNameLower,
            String modIdLower,
            String modNameLower,
            String fullIdLower
    ) {}

    private final class BlockListWidget extends ObjectSelectionList<BlockListWidget.Entry> {
        private final int rowWidth;

        BlockListWidget(Minecraft mc, int width, int height, int y, int itemHeight, int rowWidth) {
            super(mc, width, height, y, itemHeight);
            this.rowWidth = rowWidth;
        }

        void replaceEntries(List<BlockEntryData> selected, List<BlockEntryData> others) {
            this.clearEntries();
            for (BlockEntryData data : selected) {
                this.addEntry(new Entry(data));
            }
            for (BlockEntryData data : others) {
                this.addEntry(new Entry(data));
            }
            this.setScrollAmount(0);
        }

        @Override
        public int getRowWidth() {
            return rowWidth;
        }

        @Override
        protected int getScrollbarPosition() {
            // Place scrollbar cleanly outside the right edge of the wider row list
            return this.width / 2 + this.rowWidth / 2 + 6;
        }

        final class Entry extends ObjectSelectionList.Entry<Entry> {
            private final BlockEntryData data;

            Entry(BlockEntryData data) {
                this.data = data;
            }

            @Override
            public void render(GuiGraphics graphics, int index, int top, int left, int width, int height,
                               int mouseX, int mouseY, boolean hovering, float partialTick) {
                TrackerConfig config = OreTrackerMod.getConfig();
                boolean marked = oreFilterTab ? config.isOreBlacklisted(data.id) : config.isCustomBlock(data.id);

                if (marked) {
                    graphics.fill(left, top, left + width, top + height - 2, oreFilterTab ? 0x44CC3333 : 0x4433CC66);
                } else if (hovering) {
                    graphics.fill(left, top, left + width, top + height - 2, 0x22FFFFFF);
                }

                int glowColor = 0xFF000000 | BlockColorResolver.colorFor(data.block);
                // Left edge bar previews the block's glow color (with thin light border so black/dark colors stay visible)
                graphics.fill(left + 2, top + 4, left + 6, top + 22, 0x88CCCCCC);
                graphics.fill(left + 3, top + 5, left + 5, top + 21, glowColor);

                if (!data.iconStack.isEmpty()) {
                    graphics.renderFakeItem(data.iconStack, left + 9, top + 5);
                } else {
                    // Fallback tile for itemless blocks (e.g. water, lava, fire, portals)
                    graphics.fill(left + 9, top + 5, left + 25, top + 21, 0x88CCCCCC);
                    graphics.fill(left + 10, top + 6, left + 24, top + 20, glowColor);
                }

                String badge = oreFilterTab ? (marked ? "[HIDDEN]" : "") : (marked ? "[ON]" : "");
                int rightReserve = !badge.isEmpty() ? font.width(badge) + 12 : 6;
                int textLeft = left + 29;
                int maxTextWidth = Math.max(40, width - 29 - rightReserve);

                String titleText = ellipsize(data.displayName, maxTextWidth);
                Integer customColor = config.getColorOverride(data.id);
                String rawSub = data.modName + "  \u2022  " + data.id
                        + (customColor != null ? "  \u2022  " + TrackerConfig.formatHexColor(customColor) : "");
                String subtitleText = ellipsize(rawSub, maxTextWidth);
                graphics.drawString(font, titleText, textLeft, top + 4, 0xFFFFFF, false);
                graphics.drawString(font, subtitleText, textLeft, top + 14, customColor != null ? 0xDDCC88 : 0xAAAAAA, false);

                if (!badge.isEmpty()) {
                    int badgeWidth = font.width(badge);
                    int badgeColor = oreFilterTab ? 0xFF6666 : 0x55FF55;
                    graphics.drawString(font, badge, left + width - badgeWidth - 6, top + 9, badgeColor, false);
                }
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                TrackerConfig config = OreTrackerMod.getConfig();
                if (button == 0) {
                    if (oreFilterTab) {
                        config.toggleOreBlacklist(data.id);
                    } else {
                        config.toggleCustomBlock(data.id);
                        if (presetButton != null) {
                            presetButton.setMessage(presetButtonLabel(config));
                        }
                    }
                    OreTrackerMod.onConfigChanged();
                    clearButton.active = hasActiveItemsInTab(config);
                    if (selectedOnly) {
                        rebuildList(searchBox.getValue());
                    }
                    // Keep search box focused so the user can keep typing right after toggling a block
                    BlockPickerScreen.this.setFocused(searchBox);
                    return true;
                }
                if (button == 1) {
                    config.cycleColorOverride(data.id);
                    OreTrackerMod.onConfigChanged();
                    BlockPickerScreen.this.setFocused(searchBox);
                    return true;
                }
                return false;
            }

            @Override
            public Component getNarration() {
                return Component.literal(data.displayName + " (" + data.modName + ", " + data.id + ")");
            }
        }
    }
}
