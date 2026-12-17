package com.oretracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves highlight RGB colors dynamically from loaded textures:
 * - Ores (vanilla & modded): samples the matching material item sprite (ingot/gem/coal/dust/raw material),
 *   or extracts the mineral accent color from the ore block's sprite if no material item is found.
 * - Regular blocks (vanilla & modded): samples the block's own sprite (or BlockItem sprite), applying block tint.
 */
public final class BlockColorResolver {
    private static final List<String> ORE_PREFIXES = List.of(
            "red_sandstone_",
            "deepslate_",
            "blackstone_",
            "sandstone_",
            "overworld_",
            "andesite_",
            "diorite_",
            "granite_",
            "basalt_",
            "nether_",
            "glacio_",
            "mercury_",
            "stone_",
            "slate_",
            "venus_",
            "other_",
            "dense_",
            "soul_",
            "tuff_",
            "moon_",
            "mars_",
            "poor_",
            "rich_",
            "end_"
    );

    private static final Map<ResourceLocation, Integer> CACHE = new ConcurrentHashMap<>();

    private BlockColorResolver() {}

    public static void clearCache() {
        CACHE.clear();
    }

    public static int colorFor(BlockState state) {
        Block block = state.getBlock();
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return CACHE.computeIfAbsent(id, key -> computeColor(state, block, key));
    }

    public static int colorFor(Block block) {
        return colorFor(block.defaultBlockState());
    }

    private static int computeColor(BlockState state, Block block, ResourceLocation id) {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getBlockRenderer() != null && mc.getItemRenderer() != null) {
            boolean isOre = OreTrackerMod.getConfig() != null
                    ? OreTrackerMod.getConfig().isOreBlock(state)
                    : TrackerConfig.isOrePath(id.getPath());

            if (isOre) {
                Item material = findOreMaterialItem(id);
                if (material != null) {
                    Integer itemColor = sampleItemSprite(mc, material);
                    if (itemColor != null) {
                        return itemColor;
                    }
                }
                Integer oreBlockAccent = sampleBlockSprite(mc, state, true);
                if (oreBlockAccent != null) {
                    return oreBlockAccent;
                }
            } else {
                Integer blockColor = sampleBlockSprite(mc, state, false);
                if (blockColor != null) {
                    return blockColor;
                }
                Item blockItem = block.asItem();
                if (blockItem != Items.AIR) {
                    Integer itemColor = sampleItemSprite(mc, blockItem);
                    if (itemColor != null) {
                        return itemColor;
                    }
                }
            }
        }

        int mapColor = block.defaultMapColor().col;
        if (mapColor != 0) {
            return mapColor & 0xFFFFFF;
        }
        return TrackerConfig.fallbackColorForKey(id.toString());
    }

    private static Item findOreMaterialItem(ResourceLocation oreId) {
        String stem = extractMaterialStem(oreId.getPath());
        if (stem.isEmpty()) {
            return null;
        }
        String ns = oreId.getNamespace();

        // 1. Direct lookup in the same mod namespace (covers vanilla + Mekanism/Create/Thermal/AE2 naming styles)
        String[] candidates = {
                stem + "_ingot",
                "ingot_" + stem,
                stem,
                stem + "_lazuli",
                stem + "_gem",
                "gem_" + stem,
                stem + "_crystal",
                stem + "_dust",
                "dust_" + stem,
                stem + "_shard",
                stem + "_scrap",
                "raw_" + stem,
                stem + "_raw"
        };
        for (String path : candidates) {
            ResourceLocation candidateId = ResourceLocation.tryBuild(ns, path);
            if (candidateId != null && BuiltInRegistries.ITEM.containsKey(candidateId)) {
                Item item = BuiltInRegistries.ITEM.get(candidateId);
                if (item != Items.AIR) {
                    return item;
                }
            }
        }

        // 2. Cross-mod NeoForge common item tags (#c:ingots/<stem>, #c:gems/<stem>, etc.)
        String[] tagPrefixes = {"ingots/", "gems/", "raw_materials/", "dusts/"};
        for (String prefix : tagPrefixes) {
            ResourceLocation tagId = ResourceLocation.tryBuild("c", prefix + stem);
            if (tagId == null) {
                continue;
            }
            Item tagged = firstItemInTag(TagKey.create(Registries.ITEM, tagId));
            if (tagged != null) {
                return tagged;
            }
        }

        // 3. Vanilla fallback when a modded ore reuses a vanilla material (e.g. mod:granite_diamond_ore)
        if (!"minecraft".equals(ns)) {
            for (String path : new String[]{stem + "_ingot", stem, stem + "_lazuli", "raw_" + stem}) {
                ResourceLocation vanillaId = ResourceLocation.tryBuild("minecraft", path);
                if (vanillaId != null && BuiltInRegistries.ITEM.containsKey(vanillaId)) {
                    Item item = BuiltInRegistries.ITEM.get(vanillaId);
                    if (item != Items.AIR) {
                        return item;
                    }
                }
            }
        }

        return null;
    }

    private static Item firstItemInTag(TagKey<Item> tag) {
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) {
            Item item = holder.value();
            if (item != Items.AIR) {
                return item;
            }
        }
        return null;
    }

    private static Integer sampleItemSprite(Minecraft mc, Item item) {
        ItemStack stack = new ItemStack(item);
        BakedModel model = mc.getItemRenderer().getModel(stack, null, null, 0);
        if (model == null) {
            return null;
        }
        TextureAtlasSprite sprite = model.getParticleIcon();
        int[] pixels = readSpritePixels(sprite);
        if (pixels == null) {
            return null;
        }
        int baseRgb = averageOpaquePixels(pixels);
        if (baseRgb < 0) {
            return null;
        }
        int tint = mc.getItemColors().getColor(stack, 0);
        if (tint == -1) {
            tint = mc.getItemColors().getColor(stack, 1);
        }
        return applyTint(baseRgb, tint);
    }

    private static Integer sampleBlockSprite(Minecraft mc, BlockState state, boolean extractOreAccent) {
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        if (model == null) {
            return null;
        }
        TextureAtlasSprite sprite = model.getParticleIcon();
        int[] pixels = readSpritePixels(sprite);
        if (pixels == null) {
            return null;
        }
        int baseRgb = extractOreAccent ? extractOreAccentColor(pixels) : averageOpaquePixels(pixels);
        if (baseRgb < 0) {
            return null;
        }
        int tint = mc.getBlockColors().getColor(state, null, null, 0);
        return applyTint(baseRgb, tint);
    }

    private static int[] readSpritePixels(TextureAtlasSprite sprite) {
        if (sprite == null) {
            return null;
        }
        SpriteContents contents = sprite.contents();
        if (contents == null || MissingTextureAtlasSprite.getLocation().equals(contents.name())) {
            return null;
        }
        int width = contents.width();
        int height = contents.height();
        if (width <= 0 || height <= 0) {
            return null;
        }
        try {
            int[] pixels = new int[width * height];
            int idx = 0;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    pixels[idx++] = sprite.getPixelRGBA(0, x, y);
                }
            }
            return pixels;
        } catch (RuntimeException e) {
            // Sprite image may be unavailable if an external mod uses a custom dynamic sprite
            return null;
        }
    }

    /**
     * Strips rock/dimension prefixes and "_ore" suffix to find the material stem
     * (e.g. "deepslate_osmium_ore" -> "osmium", "ancient_debris" -> "netherite").
     */
    public static String extractMaterialStem(String orePath) {
        if (orePath == null || orePath.isEmpty()) {
            return "";
        }
        String stem = orePath.toLowerCase(Locale.ROOT);
        if (stem.equals("ancient_debris")) {
            return "netherite";
        }
        if (stem.endsWith("_ore")) {
            stem = stem.substring(0, stem.length() - 4);
        }
        boolean stripped;
        do {
            stripped = false;
            for (String prefix : ORE_PREFIXES) {
                if (stem.startsWith(prefix) && stem.length() > prefix.length()) {
                    stem = stem.substring(prefix.length());
                    stripped = true;
                    break;
                }
            }
        } while (stripped);
        return stem;
    }

    /**
     * Computes average RGB (0xRRGGBB) from packed ABGR pixels (NativeImage format),
     * skipping transparent pixels (alpha < 128). Returns -1 if no opaque pixels exist.
     */
    public static int averageOpaquePixels(int[] abgrPixels) {
        long rSum = 0;
        long gSum = 0;
        long bSum = 0;
        int count = 0;
        for (int abgr : abgrPixels) {
            int a = (abgr >>> 24) & 0xFF;
            if (a < 128) {
                continue;
            }
            rSum += abgr & 0xFF;
            gSum += (abgr >>> 8) & 0xFF;
            bSum += (abgr >>> 16) & 0xFF;
            count++;
        }
        if (count == 0) {
            return -1;
        }
        int r = (int) (rSum / count);
        int g = (int) (gSum / count);
        int b = (int) (bSum / count);
        return (r << 16) | (g << 8) | b;
    }

    /**
     * For ore block textures without a separate material item: ignores the dominant rock background
     * by averaging the top 20% opaque pixels furthest in RGB space from the texture's mean color.
     */
    public static int extractOreAccentColor(int[] abgrPixels) {
        int mean = averageOpaquePixels(abgrPixels);
        if (mean < 0) {
            return -1;
        }
        int meanR = (mean >>> 16) & 0xFF;
        int meanG = (mean >>> 8) & 0xFF;
        int meanB = mean & 0xFF;

        int opaqueCount = 0;
        for (int abgr : abgrPixels) {
            if (((abgr >>> 24) & 0xFF) >= 128) {
                opaqueCount++;
            }
        }
        long[] scored = new long[opaqueCount];
        int idx = 0;
        for (int abgr : abgrPixels) {
            if (((abgr >>> 24) & 0xFF) < 128) {
                continue;
            }
            int r = abgr & 0xFF;
            int g = (abgr >>> 8) & 0xFF;
            int b = (abgr >>> 16) & 0xFF;
            int dr = r - meanR;
            int dg = g - meanG;
            int db = b - meanB;
            long distSq = (long) dr * dr + (long) dg * dg + (long) db * db;
            int rgb = (r << 16) | (g << 8) | b;
            scored[idx++] = (distSq << 24) | (rgb & 0xFFFFFFL);
        }

        Arrays.sort(scored);
        int take = Math.max(1, opaqueCount / 5);
        long rSum = 0;
        long gSum = 0;
        long bSum = 0;
        for (int i = opaqueCount - take; i < opaqueCount; i++) {
            int rgb = (int) (scored[i] & 0xFFFFFFL);
            rSum += (rgb >>> 16) & 0xFF;
            gSum += (rgb >>> 8) & 0xFF;
            bSum += rgb & 0xFF;
        }
        return ((int) (rSum / take) << 16) | ((int) (gSum / take) << 8) | (int) (bSum / take);
    }

    public static int applyTint(int rgb, int tint) {
        if (tint == -1 || (tint & 0xFFFFFF) == 0xFFFFFF) {
            return rgb & 0xFFFFFF;
        }
        int r = (((rgb >>> 16) & 0xFF) * ((tint >>> 16) & 0xFF)) / 255;
        int g = (((rgb >>> 8) & 0xFF) * ((tint >>> 8) & 0xFF)) / 255;
        int b = ((rgb & 0xFF) * (tint & 0xFF)) / 255;
        return (r << 16) | (g << 8) | b;
    }
}
