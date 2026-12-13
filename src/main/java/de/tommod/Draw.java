package de.tommod;

import net.minecraft.client.gui.GuiGraphics;

/** Gemeinsame Farben und Formen im schwarz-blauen Stil. */
final class Draw {
    static final int BACKGROUND = 0xF2060A14;
    static final int CARD = 0xFF0D1529;
    static final int CARD_HOVER = 0xFF152450;
    static final int BLUE = 0xFF2F7BFF;
    static final int CYAN = 0xFF4FD1FF;
    static final int WHITE = 0xFFFFFFFF;
    static final int GRAY = 0xFF7A88A8;
    static final int GREEN = 0xFF3DDC84;
    static final int RED = 0xFFFF4D5E;

    private Draw() {
    }

    static void rounded(GuiGraphics g, int x, int y, int w, int h, int color) {
        int r = Math.min(8, Math.min(w, h) / 3);
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - d * d));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    /** Fläche mit 1 Pixel Rand. */
    static void card(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        rounded(g, x, y, w, h, border);
        rounded(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    /** Großes Fenster mit blauem Leuchten und Farbverlauf oben. */
    static void window(GuiGraphics g, int x, int y, int w, int h) {
        rounded(g, x - 3, y - 3, w + 6, h + 6, 0x262F7BFF);
        card(g, x, y, w, h, BACKGROUND, 0xFF1C3B8A);
        g.fillGradient(x + 7, y + 2, x + w - 7, y + 26, 0x552F7BFF, 0x002F7BFF);
    }

    static void dot(GuiGraphics g, int x, int y, int color) {
        g.fill(x + 1, y, x + 4, y + 5, color);
        g.fill(x, y + 1, x + 5, y + 4, color);
    }
}
