package net.freshsmp.duels;

/** Positions for movable HUD elements. A position is a fraction of the free space, so 0..1 always stays on screen. */
public final class Hud {
    private Hud() {}

    public static int x(Gfx g, float fraction, int width) {
        return Math.round(clamp(fraction) * Math.max(0, g.width() - width));
    }

    public static int y(Gfx g, float fraction, int height) {
        return Math.round(clamp(fraction) * Math.max(0, g.height() - height));
    }

    /** Inverse of {@link #x}: the fraction that puts an element of this size at pixel x. */
    public static float fraction(double pos, int size, int screen) {
        return screen <= size ? 0 : clamp((float) (pos / (screen - size)));
    }

    static float clamp(float f) {
        return Math.max(0, Math.min(1, f));
    }

    /** Scales the alpha channel of an ARGB color. */
    public static int alpha(int argb, float factor) {
        int a = Math.round((argb >>> 24) * clamp(factor));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
