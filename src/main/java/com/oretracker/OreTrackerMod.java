package com.oretracker;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = OreTrackerMod.MODID, dist = Dist.CLIENT)
public final class OreTrackerMod {
    public static final String MODID = "oretracker";

    // All three keybinds intentionally start UNBOUND so the user chooses their own keys in Controls.
    public static final KeyMapping TOGGLE_HIGHLIGHT_KEY = new KeyMapping(
            "key.oretracker.toggle_highlight",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            "key.categories.oretracker"
    );

    public static final KeyMapping SWITCH_MODE_KEY = new KeyMapping(
            "key.oretracker.switch_mode",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            "key.categories.oretracker"
    );

    public static final KeyMapping BLOCK_SEARCH_KEY = new KeyMapping(
            "key.oretracker.block_search",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            "key.categories.oretracker"
    );

    private static TrackerConfig config;
    private static BlockScanner scanner;
    private static boolean highlightActive = false;
    private static boolean openPickerNextTick = false;

    public OreTrackerMod(IEventBus modBus, ModContainer container) {
        config = new TrackerConfig();
        config.load();
        scanner = new BlockScanner(config);

        container.registerExtensionPoint(
                IConfigScreenFactory.class,
                (mod, parent) -> new BlockPickerScreen(parent)
        );

        modBus.addListener(this::onRegisterKeyMappings);
        modBus.addListener(this::onRegisterReloadListeners);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(this::onRenderGui);
        NeoForge.EVENT_BUS.addListener(this::onClientLogout);
        NeoForge.EVENT_BUS.addListener(this::onRegisterClientCommands);
    }

    public static TrackerConfig getConfig() {
        return config;
    }

    public static BlockScanner getScanner() {
        return scanner;
    }

    public static boolean isHighlightActive() {
        return highlightActive;
    }

    public static TrackerConfig.Mode getMode() {
        return config != null ? config.getMode() : TrackerConfig.Mode.ORE_TRACKING;
    }

    public static void toggleHighlight() {
        highlightActive = !highlightActive;
        if (highlightActive) {
            scanner.markDirty();
        } else {
            scanner.clear();
        }
        showActionBar(buildHighlightStatus());
    }

    public static void switchMode() {
        TrackerConfig.Mode next = config.switchMode();
        if (highlightActive) {
            scanner.markDirty();
        }
        showActionBar(Component.translatable(
                next == TrackerConfig.Mode.ORE_TRACKING
                        ? "message.oretracker.mode_ore"
                        : "message.oretracker.mode_block"
        ));
    }

    public static boolean tryOpenBlockSearch(Minecraft mc) {
        if (!config.canOpenBlockSearch()) {
            showActionBar(Component.translatable("message.oretracker.block_search_requires_block_mode"));
            return false;
        }
        mc.setScreen(new BlockPickerScreen(mc.screen));
        return true;
    }

    public static void onConfigChanged() {
        if (scanner != null) {
            scanner.markDirty();
        }
    }

    public static void requestOpenPicker() {
        openPickerNextTick = true;
    }

    private static Component buildHighlightStatus() {
        if (!highlightActive) {
            return Component.translatable("message.oretracker.highlight_off");
        }
        if (config.getMode() == TrackerConfig.Mode.ORE_TRACKING) {
            return Component.translatable("message.oretracker.highlight_on_ore");
        }
        int count = config.getCustomBlocks().size();
        if (count == 0) {
            return Component.translatable("message.oretracker.highlight_on_block_empty");
        }
        return Component.translatable("message.oretracker.highlight_on_block", count);
    }

    private static void showActionBar(Component message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(message, true);
        }
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_HIGHLIGHT_KEY);
        event.register(SWITCH_MODE_KEY);
        event.register(BLOCK_SEARCH_KEY);
    }

    private void onRegisterReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) rm -> {
            BlockColorResolver.clearCache();
            onConfigChanged();
        });
    }

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        if (openPickerNextTick) {
            openPickerNextTick = false;
            tryOpenBlockSearch(mc);
        }
        while (TOGGLE_HIGHLIGHT_KEY.consumeClick()) {
            toggleHighlight();
        }
        while (SWITCH_MODE_KEY.consumeClick()) {
            switchMode();
        }
        while (BLOCK_SEARCH_KEY.consumeClick()) {
            tryOpenBlockSearch(mc);
        }
        scanner.tick(mc.level, mc.player, highlightActive, config.getMode());
    }

    private void onRenderLevelStage(RenderLevelStageEvent event) {
        if (highlightActive) {
            HighlightRenderer.render(event, scanner.getMesh());
        }
    }

    private void onRenderGui(RenderGuiEvent.Post event) {
        ModeHudOverlay.render(event);
    }

    private void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        highlightActive = false;
        openPickerNextTick = false;
        scanner.clear();
    }

    private void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        TrackerCommands.register(event.getDispatcher(), event.getBuildContext());
    }
}
