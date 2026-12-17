package com.oretracker;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class BlockColorResolverTest {

    private static int abgr(int a, int r, int g, int b) {
        return ((a & 0xFF) << 24) | ((b & 0xFF) << 16) | ((g & 0xFF) << 8) | (r & 0xFF);
    }

    @Test
    void extractsMaterialStemFromVanillaAndModdedOreNames() {
        assertEquals("coal", BlockColorResolver.extractMaterialStem("coal_ore"));
        assertEquals("diamond", BlockColorResolver.extractMaterialStem("deepslate_diamond_ore"));
        assertEquals("netherite", BlockColorResolver.extractMaterialStem("ancient_debris"));
        assertEquals("osmium", BlockColorResolver.extractMaterialStem("deepslate_osmium_ore"));
        assertEquals("zinc", BlockColorResolver.extractMaterialStem("zinc_ore"));
        assertEquals("quartz", BlockColorResolver.extractMaterialStem("nether_quartz_ore"));
        assertEquals("uranium", BlockColorResolver.extractMaterialStem("dense_deepslate_uranium_ore"));
        assertEquals("silver", BlockColorResolver.extractMaterialStem("moon_silver_ore"));
    }

    @Test
    void averagesOpaqueSpritePixelsInAbgrFormatAndKeepsCoalBlack() {
        // Transparent border + dark black coal pixels (R=24, G=24, B=28)
        int[] coalSprite = {
                abgr(0, 255, 255, 255), abgr(0, 255, 255, 255),
                abgr(255, 24, 24, 28),  abgr(255, 20, 20, 24)
        };
        assertEquals(0x16161A, BlockColorResolver.averageOpaquePixels(coalSprite));

        // Verify red and blue channels are NOT swapped from ABGR
        int[] redSprite = {abgr(255, 240, 20, 10), abgr(0, 0, 255, 0)};
        assertEquals(0xF0140A, BlockColorResolver.averageOpaquePixels(redSprite));
    }

    @Test
    void extractsOreAccentColorIgnoringStoneBackground() {
        int[] pixels = new int[25];
        Arrays.fill(pixels, abgr(255, 125, 125, 125)); // 80% stone background
        for (int i = 0; i < 5; i++) {
            pixels[i] = abgr(255, 18, 18, 22); // 20% black coal speckles
        }
        assertEquals(0x121216, BlockColorResolver.extractOreAccentColor(pixels));
    }

    @Test
    void appliesBiomeOrItemTintCorrectly() {
        // Grayscale grass texture tinted green
        assertEquals(0x408020, BlockColorResolver.applyTint(0x808080, 0xFF80FF40));
        // Untinted (-1) leaves RGB unchanged
        assertEquals(0x123456, BlockColorResolver.applyTint(0x123456, -1));
    }
}
