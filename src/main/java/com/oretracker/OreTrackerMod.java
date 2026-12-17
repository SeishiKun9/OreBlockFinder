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
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = OreTrackerMod.MODID, dist = Dist.CLIENT)
public final class OreTrackerMod {
    public static final String MODID = "oretracker";

    // All keybinds intentionally start UNBOUND so the user assigns their own keys in Controls.
    public static final KeyMapping TOGGLE_ORES_KEY = new KeyMapping(
            "key.oretracker.toggle_ores",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            "key.categories.oretracker"
    );

    public static final KeyMapping TOGGLE_BLOCKS_KEY = new KeyMapping(
            "key.oretracker.toggle_blocks",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            "key.categories.oretracker"
    );

    public static final KeyMapping PICKER_KEY = new KeyMapping(
            "key.oretracker.picker",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            "key.categories.oretracker"
    );

    private static TrackerConfig config;
    private static BlockScanner scanner;
    private static boolean oresActive = false;
    private static boolean blocksActive = false;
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
        NeoForge.EVENT_BUS.addListener(this::onClientLogout);
        NeoForge.EVENT_BUS.addListener(this::onRegisterClientCommands);
    }

    public static TrackerConfig getConfig() {
        return config;
    }

    public static BlockScanner getScanner() {
        return scanner;
    }

    public static boolean isOresActive() {
        return oresActive;
    }

    public static boolean isBlocksActive() {
        return blocksActive;
    }

    public static void toggleOresActive() {
        oresActive = !oresActive;
        refreshScannerState();
        showActionBar(Component.translatable(
                oresActive ? "message.oretracker.ores_on" : "message.oretracker.ores_off"
        ));
    }

    public static void toggleBlocksActive() {
        blocksActive = !blocksActive;
        refreshScannerState();
        if (!blocksActive) {
            showActionBar(Component.translatable("message.oretracker.blocks_off"));
        } else if (config.getCustomBlocks().isEmpty()) {
            showActionBar(Component.translatable("message.oretracker.blocks_on_empty"));
        } else {
            showActionBar(Component.translatable("message.oretracker.blocks_on", config.getCustomBlocks().size()));
        }
    }

    public static void onConfigChanged() {
        if (scanner != null) {
            scanner.markDirty();
        }
    }

    public static void requestOpenPicker() {
        openPickerNextTick = true;
    }

    private static void refreshScannerState() {
        if (oresActive || blocksActive) {
            scanner.markDirty();
        } else {
            scanner.clear();
        }
    }

    private static void showActionBar(Component message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(message, true);
        }
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_ORES_KEY);
        event.register(TOGGLE_BLOCKS_KEY);
        event.register(PICKER_KEY);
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
            mc.setScreen(new BlockPickerScreen(null));
        }
        while (TOGGLE_ORES_KEY.consumeClick()) {
            toggleOresActive();
        }
        while (TOGGLE_BLOCKS_KEY.consumeClick()) {
            toggleBlocksActive();
        }
        while (PICKER_KEY.consumeClick()) {
            mc.setScreen(new BlockPickerScreen(mc.screen));
        }
        scanner.tick(mc.level, mc.player, oresActive, blocksActive);
    }

    private void onRenderLevelStage(RenderLevelStageEvent event) {
        if (oresActive || blocksActive) {
            HighlightRenderer.render(event, scanner.getMesh());
        }
    }

    private void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        oresActive = false;
        blocksActive = false;
        scanner.clear();
    }

    private void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        TrackerCommands.register(event.getDispatcher(), event.getBuildContext());
    }
}
