package net.freshsmp.duels;

import net.minecraft.client.gui.Font;
import net.minecraft.util.FormattedCharSequence;

/** The few 2D drawing calls we need, across the GuiGraphics (1.21.11) and GuiGraphicsExtractor (26.x) APIs. */
public final class Gfx {
    //? if >=26.1 {
    private final net.minecraft.client.gui.GuiGraphicsExtractor g;

    public Gfx(net.minecraft.client.gui.GuiGraphicsExtractor g) {
        this.g = g;
    }

    public void text(Font font, FormattedCharSequence text, int x, int y, int argb) {
        g.text(font, text, x, y, argb, true);
    }
    //?} else {
    /*private final net.minecraft.client.gui.GuiGraphics g;

    public Gfx(net.minecraft.client.gui.GuiGraphics g) {
        this.g = g;
    }

    public void text(Font font, FormattedCharSequence text, int x, int y, int argb) {
        g.drawString(font, text, x, y, argb, true);
    }
    *///?}

    public void fill(int x1, int y1, int x2, int y2, int argb) {
        g.fill(x1, y1, x2, y2, argb);
    }

    public int width() {
        return g.guiWidth();
    }

    public int height() {
        return g.guiHeight();
    }
}
