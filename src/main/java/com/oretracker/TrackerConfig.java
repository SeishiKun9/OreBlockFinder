package com.oretracker;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.Tags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Client-side tracker configuration, tracking mode, ore/block matching, and persistence.
 */
public final class TrackerConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger(OreTrackerMod.MODID);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    public static final int MIN_RADIUS = 8;
    public static final int MAX_RADIUS = 64;
    public static final int DEFAULT_RADIUS = 24;
    public static final String DEFAULT_PRESET = "Default";
    public static final int[] COLOR_PALETTE = {
            0xFFFFFF, // White
            0xFFD600, // Gold
            0x00E5FF, // Cyan
            0x00E676, // Lime
            0xFF2A2A, // Red
            0xFF66FF, // Magenta
            0xFF8C00, // Orange
            0x448AFF  // Blue
    };

    public enum Mode {
        ORE_TRACKING,
        BLOCK_TRACKING;

        public Mode next() {
            return this == ORE_TRACKING ? BLOCK_TRACKING : ORE_TRACKING;
        }

        public static Mode parseOrDefault(String raw) {
            if (raw == null || raw.isBlank()) {
                return ORE_TRACKING;
            }
            try {
                return Mode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return ORE_TRACKING;
            }
        }
    }

    private final Path configFile;
    private Mode mode = Mode.ORE_TRACKING;
    private int scanRadius = DEFAULT_RADIUS;
    private boolean hudEnabled = true;
    private boolean tracersEnabled = false;
    private String activePreset = DEFAULT_PRESET;
    private final Map<String, Set<ResourceLocation>> presets = new LinkedHashMap<>();
    private final Set<ResourceLocation> oreBlacklist = new LinkedHashSet<>();
    private final Map<ResourceLocation, Integer> colorOverrides = new LinkedHashMap<>();

    public TrackerConfig() {
        this(FMLPaths.CONFIGDIR.get().resolve(OreTrackerMod.MODID + ".json"));
    }

    public TrackerConfig(Path configFile) {
        this.configFile = configFile;
        initDefaultPresets();
    }

    private void initDefaultPresets() {
        presets.clear();
        presets.put(DEFAULT_PRESET, new LinkedHashSet<>());
        Set<ResourceLocation> loot = new LinkedHashSet<>();
        loot.add(ResourceLocation.fromNamespaceAndPath("minecraft", "chest"));
        loot.add(ResourceLocation.fromNamespaceAndPath("minecraft", "barrel"));
        loot.add(ResourceLocation.fromNamespaceAndPath("minecraft", "spawner"));
        loot.add(ResourceLocation.fromNamespaceAndPath("minecraft", "ender_chest"));
        loot.add(ResourceLocation.fromNamespaceAndPath("minecraft", "trial_spawner"));
        presets.put("Loot", loot);
        Set<ResourceLocation> nether = new LinkedHashSet<>();
        nether.add(ResourceLocation.fromNamespaceAndPath("minecraft", "ancient_debris"));
        nether.add(ResourceLocation.fromNamespaceAndPath("minecraft", "nether_quartz_ore"));
        nether.add(ResourceLocation.fromNamespaceAndPath("minecraft", "nether_gold_ore"));
        nether.add(ResourceLocation.fromNamespaceAndPath("minecraft", "glowstone"));
        nether.add(ResourceLocation.fromNamespaceAndPath("minecraft", "gilded_blackstone"));
        presets.put("Nether", nether);
        activePreset = DEFAULT_PRESET;
    }

    private Set<ResourceLocation> activeBlocksMutable() {
        return presets.computeIfAbsent(activePreset, k -> new LinkedHashSet<>());
    }

    public Mode getMode() {
        return mode;
    }

    public void setMode(Mode mode) {
        this.mode = mode != null ? mode : Mode.ORE_TRACKING;
        save();
    }

    public Mode switchMode() {
        this.mode = this.mode.next();
        save();
        return this.mode;
    }

    public boolean canOpenBlockSearch() {
        return mode == Mode.BLOCK_TRACKING;
    }

    public int getScanRadius() {
        return scanRadius;
    }

    public void setScanRadius(int radius) {
        this.scanRadius = clampRadius(radius);
        save();
    }

    public boolean isHudEnabled() {
        return hudEnabled;
    }

    public void setHudEnabled(boolean hudEnabled) {
        this.hudEnabled = hudEnabled;
        save();
    }

    public boolean toggleHud() {
        this.hudEnabled = !this.hudEnabled;
        save();
        return this.hudEnabled;
    }

    public boolean isTracersEnabled() {
        return tracersEnabled;
    }

    public void setTracersEnabled(boolean tracersEnabled) {
        this.tracersEnabled = tracersEnabled;
        save();
    }

    public boolean toggleTracers() {
        this.tracersEnabled = !this.tracersEnabled;
        save();
        return this.tracersEnabled;
    }

    public String getActivePreset() {
        return activePreset;
    }

    public List<String> getPresetNames() {
        return List.copyOf(presets.keySet());
    }

    public boolean selectPreset(String name) {
        String existing = findPresetKey(name);
        if (existing == null) {
            return false;
        }
        this.activePreset = existing;
        save();
        return true;
    }

    public String cyclePreset() {
        List<String> names = new ArrayList<>(presets.keySet());
        if (names.isEmpty()) {
            initDefaultPresets();
            save();
            return activePreset;
        }
        int idx = names.indexOf(activePreset);
        activePreset = names.get((idx + 1) % names.size());
        save();
        return activePreset;
    }

    public boolean savePreset(String name) {
        String clean = sanitizePresetName(name);
        if (clean == null) {
            return false;
        }
        String key = findPresetKey(clean);
        String targetKey = key != null ? key : clean;
        presets.put(targetKey, new LinkedHashSet<>(activeBlocksMutable()));
        this.activePreset = targetKey;
        save();
        return true;
    }

    public boolean deletePreset(String name) {
        String existing = findPresetKey(name);
        if (existing == null || presets.size() <= 1) {
            return false;
        }
        presets.remove(existing);
        if (existing.equals(activePreset)) {
            activePreset = presets.keySet().iterator().next();
        }
        save();
        return true;
    }

    private String findPresetKey(String name) {
        String clean = sanitizePresetName(name);
        if (clean == null) {
            return null;
        }
        if (presets.containsKey(clean)) {
            return clean;
        }
        for (String existing : presets.keySet()) {
            if (existing.equalsIgnoreCase(clean)) {
                return existing;
            }
        }
        return null;
    }

    private static String sanitizePresetName(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Set<ResourceLocation> getCustomBlocks() {
        return Collections.unmodifiableSet(activeBlocksMutable());
    }

    public boolean isCustomBlock(ResourceLocation id) {
        return activeBlocksMutable().contains(id);
    }

    public boolean toggleCustomBlock(ResourceLocation id) {
        Set<ResourceLocation> active = activeBlocksMutable();
        boolean added;
        if (active.contains(id)) {
            active.remove(id);
            added = false;
        } else {
            active.add(id);
            added = true;
        }
        save();
        return added;
    }

    public boolean addCustomBlock(ResourceLocation id) {
        boolean added = activeBlocksMutable().add(id);
        if (added) {
            save();
        }
        return added;
    }

    public boolean removeCustomBlock(ResourceLocation id) {
        boolean removed = activeBlocksMutable().remove(id);
        if (removed) {
            save();
        }
        return removed;
    }

    public void clearCustomBlocks() {
        Set<ResourceLocation> active = activeBlocksMutable();
        if (!active.isEmpty()) {
            active.clear();
            save();
        }
    }

    public Set<ResourceLocation> getOreBlacklist() {
        return Collections.unmodifiableSet(oreBlacklist);
    }

    public boolean isOreBlacklisted(ResourceLocation id) {
        return oreBlacklist.contains(id);
    }

    public boolean toggleOreBlacklist(ResourceLocation id) {
        boolean hidden;
        if (oreBlacklist.contains(id)) {
            oreBlacklist.remove(id);
            hidden = false;
        } else {
            oreBlacklist.add(id);
            hidden = true;
        }
        save();
        return hidden;
    }

    public boolean blacklistOre(ResourceLocation id) {
        boolean added = oreBlacklist.add(id);
        if (added) {
            save();
        }
        return added;
    }

    public boolean unblacklistOre(ResourceLocation id) {
        boolean removed = oreBlacklist.remove(id);
        if (removed) {
            save();
        }
        return removed;
    }

    public void clearOreBlacklist() {
        if (!oreBlacklist.isEmpty()) {
            oreBlacklist.clear();
            save();
        }
    }

    public Integer getColorOverride(ResourceLocation id) {
        return colorOverrides.get(id);
    }

    public Map<ResourceLocation, Integer> getColorOverrides() {
        return Collections.unmodifiableMap(colorOverrides);
    }

    public void setColorOverride(ResourceLocation id, Integer rgb) {
        if (rgb == null) {
            if (colorOverrides.remove(id) != null) {
                save();
            }
        } else {
            colorOverrides.put(id, rgb & 0xFFFFFF);
            save();
        }
    }

    /**
     * Cycles Auto (null) -> high-contrast palette colors -> Auto (null).
     */
    public Integer cycleColorOverride(ResourceLocation id) {
        Integer current = colorOverrides.get(id);
        Integer next;
        if (current == null) {
            next = COLOR_PALETTE[0];
        } else {
            int idx = -1;
            for (int i = 0; i < COLOR_PALETTE.length; i++) {
                if (COLOR_PALETTE[i] == current) {
                    idx = i;
                    break;
                }
            }
            next = (idx >= 0 && idx + 1 < COLOR_PALETTE.length) ? COLOR_PALETTE[idx + 1] : null;
        }
        setColorOverride(id, next);
        return next;
    }

    public static Integer parseHexColor(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("#")) {
            trimmed = trimmed.substring(1);
        }
        if (trimmed.length() != 6) {
            return null;
        }
        try {
            return Integer.parseInt(trimmed, 16) & 0xFFFFFF;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String formatHexColor(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public boolean isOreBlock(BlockState state) {
        if (state.isAir()) {
            return false;
        }
        if (state.is(Tags.Blocks.ORES)) {
            return true;
        }
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return isOrePath(id.getPath());
    }

    public boolean isSelectedCustomBlock(BlockState state) {
        Set<ResourceLocation> active = activeBlocksMutable();
        if (state.isAir() || active.isEmpty()) {
            return false;
        }
        Block block = state.getBlock();
        return active.contains(BuiltInRegistries.BLOCK.getKey(block));
    }

    public boolean matches(BlockState state, Mode activeMode) {
        if (state.isAir()) {
            return false;
        }
        if (activeMode == Mode.BLOCK_TRACKING) {
            return isSelectedCustomBlock(state);
        }
        if (!isOreBlock(state)) {
            return false;
        }
        return !oreBlacklist.contains(BuiltInRegistries.BLOCK.getKey(state.getBlock()));
    }

    /**
     * Fallback for mods that do not tag their ores with #c:ores.
     * Avoids broad prefixes like "ore_" so modded machines (e.g. ore_washer) are not false-flagged.
     */
    public static boolean isOrePath(String path) {
        if (path == null || path.isEmpty()) {
            return false;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.equals("ancient_debris")
                || lower.equals("ore")
                || lower.endsWith("_ore");
    }

    public static int clampRadius(int radius) {
        return Math.max(MIN_RADIUS, Math.min(MAX_RADIUS, radius));
    }

    /**
     * Deterministic fallback RGB (0xRRGGBB) used only when neither a texture sprite nor map color is available.
     */
    public static int fallbackColorForKey(String fullId) {
        int hash = fullId.hashCode();
        float hue = ((hash & 0x7FFFFFFF) % 360) / 360.0f;
        return hsvToRgb(hue, 0.80f, 1.0f);
    }

    private static int hsvToRgb(float hue, float saturation, float value) {
        float h = (hue - (float) Math.floor(hue)) * 6.0f;
        int sector = (int) Math.floor(h);
        float f = h - sector;
        float p = value * (1.0f - saturation);
        float q = value * (1.0f - saturation * f);
        float t = value * (1.0f - saturation * (1.0f - f));
        float r, g, b;
        switch (sector % 6) {
            case 0 -> { r = value; g = t; b = p; }
            case 1 -> { r = q; g = value; b = p; }
            case 2 -> { r = p; g = value; b = t; }
            case 3 -> { r = p; g = q; b = value; }
            case 4 -> { r = t; g = p; b = value; }
            default -> { r = value; g = p; b = q; }
        }
        int ri = Math.round(r * 255.0f) & 0xFF;
        int gi = Math.round(g * 255.0f) & 0xFF;
        int bi = Math.round(b * 255.0f) & 0xFF;
        return (ri << 16) | (gi << 8) | bi;
    }

    public void load() {
        if (!Files.exists(configFile)) {
            return;
        }
        try {
            String raw = Files.readString(configFile);
            StoredData data = GSON.fromJson(raw, StoredData.class);
            if (data == null) {
                return;
            }
            this.mode = Mode.parseOrDefault(data.mode);
            this.scanRadius = clampRadius(data.scanRadius);
            this.hudEnabled = data.hudEnabled;
            this.tracersEnabled = data.tracersEnabled;
            if (data.presets != null && !data.presets.isEmpty()) {
                this.presets.clear();
                for (Map.Entry<String, List<String>> entry : data.presets.entrySet()) {
                    String name = sanitizePresetName(entry.getKey());
                    if (name == null) {
                        continue;
                    }
                    Set<ResourceLocation> set = new LinkedHashSet<>();
                    if (entry.getValue() != null) {
                        for (String rawId : entry.getValue()) {
                            if (rawId == null || rawId.isBlank()) {
                                continue;
                            }
                            ResourceLocation parsed = ResourceLocation.tryParse(rawId.trim());
                            if (parsed != null) {
                                set.add(parsed);
                            }
                        }
                    }
                    this.presets.put(name, set);
                }
                if (this.presets.isEmpty()) {
                    initDefaultPresets();
                } else {
                    String loadedActive = sanitizePresetName(data.activePreset);
                    this.activePreset = (loadedActive != null && this.presets.containsKey(loadedActive))
                            ? loadedActive
                            : this.presets.keySet().iterator().next();
                }
            } else {
                // Migrate legacy configs that stored only customBlocks
                initDefaultPresets();
                Set<ResourceLocation> def = activeBlocksMutable();
                def.clear();
                if (data.customBlocks != null) {
                    for (String entry : data.customBlocks) {
                        if (entry == null || entry.isBlank()) {
                            continue;
                        }
                        ResourceLocation parsed = ResourceLocation.tryParse(entry.trim());
                        if (parsed != null) {
                            def.add(parsed);
                        }
                    }
                }
            }
            this.oreBlacklist.clear();
            if (data.oreBlacklist != null) {
                for (String entry : data.oreBlacklist) {
                    if (entry == null || entry.isBlank()) {
                        continue;
                    }
                    ResourceLocation parsed = ResourceLocation.tryParse(entry.trim());
                    if (parsed != null) {
                        this.oreBlacklist.add(parsed);
                    }
                }
            }
            this.colorOverrides.clear();
            if (data.colorOverrides != null) {
                for (Map.Entry<String, String> entry : data.colorOverrides.entrySet()) {
                    ResourceLocation id = entry.getKey() != null ? ResourceLocation.tryParse(entry.getKey().trim()) : null;
                    Integer rgb = parseHexColor(entry.getValue());
                    if (id != null && rgb != null) {
                        this.colorOverrides.put(id, rgb);
                    }
                }
            }
        } catch (IOException | JsonParseException e) {
            LOGGER.warn("Failed to read {}, using defaults: {}", configFile, e.getMessage());
        }
    }

    public void save() {
        StoredData data = new StoredData();
        data.mode = this.mode.name();
        data.scanRadius = this.scanRadius;
        data.hudEnabled = this.hudEnabled;
        data.tracersEnabled = this.tracersEnabled;
        data.activePreset = this.activePreset;
        data.presets = new LinkedHashMap<>(this.presets.size());
        for (Map.Entry<String, Set<ResourceLocation>> entry : this.presets.entrySet()) {
            List<String> ids = new ArrayList<>(entry.getValue().size());
            for (ResourceLocation id : entry.getValue()) {
                ids.add(id.toString());
            }
            data.presets.put(entry.getKey(), ids);
        }
        Set<ResourceLocation> active = activeBlocksMutable();
        data.customBlocks = new ArrayList<>(active.size());
        for (ResourceLocation id : active) {
            data.customBlocks.add(id.toString());
        }
        data.oreBlacklist = new ArrayList<>(this.oreBlacklist.size());
        for (ResourceLocation id : this.oreBlacklist) {
            data.oreBlacklist.add(id.toString());
        }
        data.colorOverrides = new LinkedHashMap<>(this.colorOverrides.size());
        for (Map.Entry<ResourceLocation, Integer> entry : this.colorOverrides.entrySet()) {
            data.colorOverrides.put(entry.getKey().toString(), formatHexColor(entry.getValue()));
        }
        try {
            Path parent = configFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = configFile.resolveSibling(configFile.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(data));
            try {
                Files.move(tmp, configFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, configFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to save {}: {}", configFile, e.getMessage());
        }
    }

    private static final class StoredData {
        String mode = Mode.ORE_TRACKING.name();
        int scanRadius = DEFAULT_RADIUS;
        boolean hudEnabled = true;
        boolean tracersEnabled = false;
        String activePreset = DEFAULT_PRESET;
        Map<String, List<String>> presets = new LinkedHashMap<>();
        List<String> customBlocks = new ArrayList<>();
        List<String> oreBlacklist = new ArrayList<>();
        Map<String, String> colorOverrides = new LinkedHashMap<>();
    }
}
