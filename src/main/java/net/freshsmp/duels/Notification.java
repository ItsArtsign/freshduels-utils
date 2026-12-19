package net.freshsmp.duels;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * Alerts drawn on the HUD at the position set in the HUD editor: dark panel with a drop shadow,
 * a colored strip on the left, a title and wrapped text. Newest first; stacks away from the nearest edge.
 */
public final class Notification {
    public static final int WIDTH = 170;
    private static final int TEXT_X = 11;
    private static final long DURATION_MS = 5000;
    private static final long FADE_MS = 250;
    private static final int MAX = 4;
    private static final int GAP = 4;

    // Client thread only.
    private static final List<Notification> active = new ArrayList<>();

    private final int color;
    private final Component title;
    private final List<FormattedCharSequence> lines;
    private final long created = System.currentTimeMillis();

    private Notification(int color, Component title, Component text) {
        this.color = color;
        this.title = title;
        this.lines = Minecraft.getInstance().font.split(text, WIDTH - TEXT_X - 6);
    }

    /** Shows an alert. Call on the client thread. @param color RGB or {@link DuelsClient#RAINBOW} */
    public static void show(int color, String title, String text) {
        active.add(0, new Notification(color, Component.literal(title), Component.literal(text)));
        if (active.size() > MAX) active.remove(active.size() - 1);
    }

    public static void clear() {
        active.clear();
    }

    int height() {
        return Math.max(32, 22 + lines.size() * 10);
    }

    public static void render(Gfx g) {
        long now = System.currentTimeMillis();
        active.removeIf(n -> now - n.created > DURATION_MS);
        if (active.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        Config config = DuelsClient.config;
        int x = Hud.x(g, config.alertsX, WIDTH);
        boolean up = config.alertsY > 0.5f; // near the bottom, grow upwards
        int y = Hud.y(g, config.alertsY, active.get(0).height());
        for (Notification n : active) {
            long age = now - n.created;
            float alpha = Math.min(1f, Math.min(age, DURATION_MS - age) / (float) FADE_MS);
            if (alpha > 0.05f) n.draw(g, font, x, y, alpha);
            int step = n.height() + GAP;
            y += up ? -step : step;
        }
    }

    /** Also used by the HUD editor for its preview. */
    void draw(Gfx g, Font font, int x, int y, float alpha) {
        int h = height();
        g.fill(x + 3, y + 4, x + WIDTH + 3, y + h + 4, Hud.alpha(0x70000000, alpha)); // drop shadow
        g.fill(x, y, x + WIDTH, y + h, Hud.alpha(0xF2141519, alpha)); // panel
        g.fill(x, y, x + WIDTH, y + 1, Hud.alpha(0x26FFFFFF, alpha)); // top highlight
        g.fill(x, y + h - 1, x + WIDTH, y + h, Hud.alpha(0x80000000, alpha)); // bottom edge
        g.fill(x, y, x + 3, y + h, Hud.alpha(0xFF000000 | DuelsClient.rgb(color), alpha)); // side color
        if (alpha < 0.1f) return; // the font renderer treats near-zero alpha as opaque
        g.text(font, title.getVisualOrderText(), x + TEXT_X, y + 7, Hud.alpha(0xFFFFFFFF, alpha));
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), x + TEXT_X, y + 19 + i * 10, Hud.alpha(0xFFB4B9C2, alpha));
        }
    }

    static Notification sample() {
        return new Notification(0xFC9C46, Component.literal("Alerts"), Component.literal("Teammate joins, pings, deaths and extractions show here."));
    }
}
