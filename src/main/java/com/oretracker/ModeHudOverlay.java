package com.oretracker;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * Compact top-left HUD pill showing active tracking mode, active preset, glow status,
 * and live distance to the nearest matched ore or block.
 */
public final class ModeHudOverlay {
    private static final int MAX_LABEL_CHARS = 28;

    private ModeHudOverlay() {}

    public static void render(RenderGuiEvent.Post event) {
        TrackerConfig config = OreTrackerMod.getConfig();
        if (config == null || !config.isHudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen()) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        Font font = mc.font;
        boolean active = OreTrackerMod.isHighlightActive();
        boolean oreMode = config.getMode() == TrackerConfig.Mode.ORE_TRACKING;

        String modeText = oreMode
                ? "Ore Mode"
                : "Block Mode (" + truncateLabel(config.getActivePreset(), 14) + ")";
        String stateText = active ? "[ON]" : "[OFF]";
        String line1 = modeText + " ";
        int line1Width = font.width(line1) + font.width(stateText);

        BlockScanner.NearestTarget nearest = active ? OreTrackerMod.getScanner().getNearest() : null;
        String line2 = null;
        int line2Width = 0;
        if (nearest != null) {
            double distSq = mc.player.blockPosition().distSqr(nearest.pos());
            line2 = truncateLabel(nearest.blockName(), MAX_LABEL_CHARS) + " \u2022 " + formatDistance(distSq);
            line2Width = 10 + font.width(line2);
        } else if (active) {
            line2 = (!oreMode && config.getCustomBlocks().isEmpty())
                    ? "No blocks picked"
                    : "No targets in " + config.getScanRadius() + "m";
            line2Width = font.width(line2);
        }

        int x = 6;
        int y = 6;
        int padX = 6;
        int padY = 4;
        int boxWidth = Math.max(line1Width, line2Width) + padX * 2;
        int boxHeight = (line2 != null ? 21 : 10) + padY * 2;

        graphics.fill(x, y, x + boxWidth, y + boxHeight, 0x9910141A);
        graphics.fill(x, y, x + 2, y + boxHeight, active ? 0xFF55FF55 : 0xFF888888);

        int textX = x + padX;
        int textY = y + padY;
        graphics.drawString(font, line1, textX, textY, 0xFFFFFF, false);
        graphics.drawString(font, stateText, textX + font.width(line1), textY, active ? 0x55FF55 : 0xAAAAAA, false);

        if (line2 != null) {
            int row2Y = textY + 11;
            if (nearest != null) {
                graphics.fill(textX, row2Y + 1, textX + 7, row2Y + 8, 0x88CCCCCC);
                graphics.fill(textX + 1, row2Y + 2, textX + 6, row2Y + 7, 0xFF000000 | nearest.rgb());
                graphics.drawString(font, line2, textX + 10, row2Y, 0xE0E0E0, false);
            } else {
                graphics.drawString(font, line2, textX, row2Y, 0x999999, false);
            }
        }
    }

    public static String formatDistance(double distSq) {
        long meters = Math.max(0L, Math.round(Math.sqrt(Math.max(0.0, distSq))));
        return meters + "m";
    }

    public static String truncateLabel(String text, int maxChars) {
        if (text == null || maxChars <= 3 || text.length() <= maxChars) {
            return text == null ? "" : text;
        }
        return text.substring(0, maxChars - 3) + "...";
    }
}
