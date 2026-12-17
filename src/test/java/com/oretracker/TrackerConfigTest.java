package com.oretracker;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class TrackerConfigTest {

    @Test
    void detectsVanillaAndModdedOrePathsWithoutFalsePositives() {
        assertTrue(TrackerConfig.isOrePath("diamond_ore"));
        assertTrue(TrackerConfig.isOrePath("deepslate_zinc_ore"));
        assertTrue(TrackerConfig.isOrePath("nether_osmium_ore"));
        assertTrue(TrackerConfig.isOrePath("ancient_debris"));

        assertFalse(TrackerConfig.isOrePath("stone"));
        assertFalse(TrackerConfig.isOrePath("ore_washer"));
        assertFalse(TrackerConfig.isOrePath("spore_blossom"));
        assertFalse(TrackerConfig.isOrePath("deepslate_core"));
        assertFalse(TrackerConfig.isOrePath(""));
        assertFalse(TrackerConfig.isOrePath(null));
    }

    @Test
    void clampsScanRadiusToValidRange() {
        assertEquals(TrackerConfig.MIN_RADIUS, TrackerConfig.clampRadius(1));
        assertEquals(TrackerConfig.MAX_RADIUS, TrackerConfig.clampRadius(500));
        assertEquals(32, TrackerConfig.clampRadius(32));
    }

    @Test
    void persistsAndReloadsModeAndCustomModdedBlocks(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("oretracker.json");
        TrackerConfig saved = new TrackerConfig(file);
        assertEquals(TrackerConfig.Mode.ORE_TRACKING, saved.getMode());
        assertFalse(saved.canOpenBlockSearch());

        assertEquals(TrackerConfig.Mode.BLOCK_TRACKING, saved.switchMode());
        assertTrue(saved.canOpenBlockSearch());

        saved.setScanRadius(48);
        ResourceLocation moddedBlock = ResourceLocation.fromNamespaceAndPath("create", "zinc_ore");
        ResourceLocation spawner = ResourceLocation.fromNamespaceAndPath("minecraft", "spawner");
        assertTrue(saved.addCustomBlock(moddedBlock));
        assertTrue(saved.addCustomBlock(spawner));

        assertTrue(Files.exists(file));

        TrackerConfig loaded = new TrackerConfig(file);
        loaded.load();

        assertEquals(TrackerConfig.Mode.BLOCK_TRACKING, loaded.getMode());
        assertTrue(loaded.canOpenBlockSearch());
        assertEquals(48, loaded.getScanRadius());
        assertTrue(loaded.isCustomBlock(moddedBlock));
        assertTrue(loaded.isCustomBlock(spawner));
        assertEquals(2, loaded.getCustomBlocks().size());
    }

    @Test
    void modeParsingFallsBackToOreTrackingOnInvalidInput() {
        assertEquals(TrackerConfig.Mode.ORE_TRACKING, TrackerConfig.Mode.parseOrDefault(null));
        assertEquals(TrackerConfig.Mode.ORE_TRACKING, TrackerConfig.Mode.parseOrDefault("unknown_mode"));
        assertEquals(TrackerConfig.Mode.BLOCK_TRACKING, TrackerConfig.Mode.parseOrDefault("block_tracking"));
        assertEquals(TrackerConfig.Mode.ORE_TRACKING, TrackerConfig.Mode.BLOCK_TRACKING.next());
    }

    @Test
    void ignoresCorruptConfigGracefully(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("oretracker.json");
        Files.writeString(file, "{not valid json");

        TrackerConfig cfg = new TrackerConfig(file);
        assertDoesNotThrow(cfg::load);
        assertEquals(TrackerConfig.DEFAULT_RADIUS, cfg.getScanRadius());
    }

    @Test
    void producesDeterministicFallbackColors() {
        int c1 = TrackerConfig.fallbackColorForKey("mekanism:osmium_ore");
        int c2 = TrackerConfig.fallbackColorForKey("mekanism:osmium_ore");
        assertEquals(c1, c2);
        assertNotEquals(0, c1);
    }

    @Test
    void searchesBySpecificBlockOrModName() {
        assertTrue(BlockPickerScreen.matchesQuery(
                "zinc", "zinc ore", "create", "create", "create:zinc_ore"));
        assertTrue(BlockPickerScreen.matchesQuery(
                "applied energistics", "certus quartz ore", "ae2", "applied energistics 2", "ae2:quartz_ore"));
        assertTrue(BlockPickerScreen.matchesQuery(
                "ae2", "me controller", "ae2", "applied energistics 2", "ae2:controller"));
        assertTrue(BlockPickerScreen.matchesQuery(
                "mekanism osmium", "osmium ore", "mekanism", "mekanism", "mekanism:osmium_ore"));
        assertTrue(BlockPickerScreen.matchesQuery(
                "@create", "cogwheel", "create", "create", "create:cogwheel"));
        assertFalse(BlockPickerScreen.matchesQuery(
                "@create", "creative block", "othermod", "other mod", "othermod:creative_block"));
    }

    @Test
    void resolvesFluidBucketItemsForLiquidBlocks() {
        assertEquals(net.minecraft.world.item.Items.WATER_BUCKET,
                BlockPickerScreen.resolveDisplayItem(net.minecraft.world.level.block.Blocks.WATER));
        assertEquals(net.minecraft.world.item.Items.LAVA_BUCKET,
                BlockPickerScreen.resolveDisplayItem(net.minecraft.world.level.block.Blocks.LAVA));
        assertEquals(net.minecraft.world.item.Items.STONE,
                BlockPickerScreen.resolveDisplayItem(net.minecraft.world.level.block.Blocks.STONE));
        assertEquals(net.minecraft.world.item.Items.AIR,
                BlockPickerScreen.resolveDisplayItem(net.minecraft.world.level.block.Blocks.AIR));
    }

    @Test
    void selectedOnlyFilterRestrictsListToSelectedMatches() {
        assertTrue(BlockPickerScreen.shouldIncludeEntry(false, false, true));
        assertTrue(BlockPickerScreen.shouldIncludeEntry(true, true, true));
        assertFalse(BlockPickerScreen.shouldIncludeEntry(true, false, true));
        assertFalse(BlockPickerScreen.shouldIncludeEntry(true, true, false));
    }

    @Test
    void cyclesPersistsAndParsesCustomColorOverrides(@TempDir Path tempDir) {
        Path file = tempDir.resolve("oretracker.json");
        TrackerConfig cfg = new TrackerConfig(file);
        ResourceLocation coal = ResourceLocation.fromNamespaceAndPath("minecraft", "coal_ore");

        assertNull(cfg.getColorOverride(coal));
        assertEquals(TrackerConfig.COLOR_PALETTE[0], cfg.cycleColorOverride(coal));
        for (int i = 1; i < TrackerConfig.COLOR_PALETTE.length; i++) {
            assertEquals(TrackerConfig.COLOR_PALETTE[i], cfg.cycleColorOverride(coal));
        }
        assertNull(cfg.cycleColorOverride(coal)); // Wraps back to Auto (null)

        cfg.setColorOverride(coal, 0x12ABEF);
        TrackerConfig reloaded = new TrackerConfig(file);
        reloaded.load();
        assertEquals(0x12ABEF, reloaded.getColorOverride(coal));

        assertEquals(0x00E5FF, TrackerConfig.parseHexColor("#00e5ff"));
        assertEquals(0xFFFFFF, TrackerConfig.parseHexColor("FFFFFF"));
        assertNull(TrackerConfig.parseHexColor("nothex"));
        assertNull(TrackerConfig.parseHexColor("#FFF"));
    }

    @Test
    void persistsAndAppliesOreBlacklistInOreMode(@TempDir Path tempDir) {
        Path file = tempDir.resolve("oretracker.json");
        TrackerConfig cfg = new TrackerConfig(file);
        ResourceLocation coalId = ResourceLocation.fromNamespaceAndPath("minecraft", "coal_ore");
        var coalState = net.minecraft.world.level.block.Blocks.COAL_ORE.defaultBlockState();
        var diamondState = net.minecraft.world.level.block.Blocks.DIAMOND_ORE.defaultBlockState();

        assertTrue(cfg.matches(coalState, TrackerConfig.Mode.ORE_TRACKING));
        assertTrue(cfg.blacklistOre(coalId));
        assertFalse(cfg.matches(coalState, TrackerConfig.Mode.ORE_TRACKING));
        assertTrue(cfg.matches(diamondState, TrackerConfig.Mode.ORE_TRACKING));

        TrackerConfig reloaded = new TrackerConfig(file);
        reloaded.load();
        assertTrue(reloaded.isOreBlacklisted(coalId));
        assertFalse(reloaded.matches(coalState, TrackerConfig.Mode.ORE_TRACKING));

        assertTrue(reloaded.unblacklistOre(coalId));
        assertTrue(reloaded.matches(coalState, TrackerConfig.Mode.ORE_TRACKING));
    }

    @Test
    void persistsHudToggleAndFormatsNearestDistance(@TempDir Path tempDir) {
        Path file = tempDir.resolve("oretracker.json");
        TrackerConfig cfg = new TrackerConfig(file);
        assertTrue(cfg.isHudEnabled());
        assertFalse(cfg.toggleHud());

        TrackerConfig reloaded = new TrackerConfig(file);
        reloaded.load();
        assertFalse(reloaded.isHudEnabled());

        assertEquals("0m", ModeHudOverlay.formatDistance(0));
        assertEquals("14m", ModeHudOverlay.formatDistance(196));
        assertEquals("5m", ModeHudOverlay.formatDistance(24.9));
        assertEquals("Short", ModeHudOverlay.truncateLabel("Short", 14));
        assertEquals("Very Long M...", ModeHudOverlay.truncateLabel("Very Long Modded Block Name", 14));
    }

    @Test
    void persistsTracersToggle(@TempDir Path tempDir) {
        Path file = tempDir.resolve("oretracker.json");
        TrackerConfig cfg = new TrackerConfig(file);
        assertFalse(cfg.isTracersEnabled());
        assertTrue(cfg.toggleTracers());

        TrackerConfig reloaded = new TrackerConfig(file);
        reloaded.load();
        assertTrue(reloaded.isTracersEnabled());
    }

    @Test
    void managesSavedBlockPresetsAndMigratesLegacyConfig(@TempDir Path tempDir) throws Exception {
        Path file = tempDir.resolve("oretracker.json");
        TrackerConfig cfg = new TrackerConfig(file);
        assertEquals(TrackerConfig.DEFAULT_PRESET, cfg.getActivePreset());
        assertTrue(cfg.getPresetNames().contains("Loot"));
        assertTrue(cfg.getPresetNames().contains("Nether"));

        ResourceLocation spawner = ResourceLocation.fromNamespaceAndPath("minecraft", "spawner");
        cfg.addCustomBlock(spawner);
        assertTrue(cfg.savePreset("Mining"));
        assertEquals("Mining", cfg.getActivePreset());
        assertTrue(cfg.isCustomBlock(spawner));

        assertTrue(cfg.selectPreset("loot")); // Case-insensitive match
        assertEquals("Loot", cfg.getActivePreset());
        assertTrue(cfg.isCustomBlock(ResourceLocation.fromNamespaceAndPath("minecraft", "chest")));
        assertFalse(cfg.selectPreset("nonexistent_typo"));
        assertEquals("Loot", cfg.getActivePreset());

        assertTrue(cfg.deletePreset("nether")); // Case-insensitive delete
        assertFalse(cfg.getPresetNames().contains("Nether"));

        TrackerConfig reloaded = new TrackerConfig(file);
        reloaded.load();
        assertEquals("Loot", reloaded.getActivePreset());
        assertTrue(reloaded.getPresetNames().contains("Mining"));
        assertFalse(reloaded.getPresetNames().contains("Nether"));

        // Verify legacy config without presets map migrates customBlocks into Default
        Path legacyFile = tempDir.resolve("legacy.json");
        Files.writeString(legacyFile, "{\"scanRadius\":32,\"customBlocks\":[\"create:zinc_ore\"]}");
        TrackerConfig legacy = new TrackerConfig(legacyFile);
        legacy.load();
        assertEquals(TrackerConfig.DEFAULT_PRESET, legacy.getActivePreset());
        assertTrue(legacy.isCustomBlock(ResourceLocation.fromNamespaceAndPath("create", "zinc_ore")));
    }
}
