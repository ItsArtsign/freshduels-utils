package net.freshsmp.duels;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Extractions. Our own /extract countdown is read from the server's messages and shared with the team;
 * teammates' extractions are drawn on our HUD with a live countdown (the extracting player already has
 * the server's own actionbar). The server sends (on play.freshsmp.fun):
 * chat "Extraction started! Stay still for 30s to extract.", actionbar "Extracting ▶ 29s",
 * chat "Extraction cancelled! You moved." The success message isn't known, so a countdown that runs
 * out without a cancel counts as a success.
 */
public final class Extraction {
    private static final Pattern STARTED = Pattern.compile("extraction started.*?(\\d+)\\s*s", Pattern.CASE_INSENSITIVE);
    private static final Pattern TICKING = Pattern.compile("extracting\\D*(\\d+)\\s*s", Pattern.CASE_INSENSITIVE);
    private static final int DEFAULT_SECONDS = 30;
    /** How long after the countdown ends we wait for a cancel before calling it a success. */
    private static final long GRACE_MS = 2500;
    public static final int WIDTH = 182;
    public static final int ROW = 28;

    // Our own extraction. Client thread only.
    private static long endsAt;
    private static int total;
    private static Vec3 pos;
    private static String dim;

    /** Teammates currently extracting, shown on the HUD. Client thread only. */
    private record Teammate(String name, int color, long endsAt, int total) {}
    private static final Map<UUID, Teammate> teammates = new LinkedHashMap<>();

    private Extraction() {}

    public static boolean active() {
        return endsAt != 0;
    }

    /** Every system/actionbar message from the server. */
    public static void onMessage(Component message, boolean overlay) {
        String text = message.getString();
        String lower = text.toLowerCase(Locale.ROOT);
        if (!lower.contains("extract")) return;
        // Plugins often relay player chat as system messages ("Name: text"); don't let "I extracted!" count.
        if (!overlay && (text.contains(":") || text.contains("»"))) return;

        Matcher m;
        if (!overlay && (m = STARTED.matcher(text)).find()) {
            start(Integer.parseInt(m.group(1)));
        } else if (overlay && (m = TICKING.matcher(text)).find()) {
            int left = Integer.parseInt(m.group(1));
            if (!active()) start(Math.max(left + 1, DEFAULT_SECONDS));
            endsAt = System.currentTimeMillis() + left * 1000L; // resync to the server's clock
        } else if (lower.contains("cancel") || lower.contains("fail") || lower.contains("interrupt")) {
            finish("cancel");
        } else if (lower.contains("success") || lower.contains("extracted") || lower.contains("complete")) {
            finish("done");
        }
    }

    private static void start(int seconds) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) return;
        boolean restart = active();
        total = seconds > 0 && seconds <= 300 ? seconds : DEFAULT_SECONDS;
        endsAt = System.currentTimeMillis() + total * 1000L;
        pos = minecraft.player.position();
        dim = DuelsClient.currentDimension();
        if (!restart) DuelsClient.extraction("start", dim, pos, total);
    }

    /** Ends our extraction and tells the team; no-op when none is running. */
    public static void finish(String state) {
        if (!active()) return;
        endsAt = 0;
        DuelsClient.extraction(state, dim, pos, total);
    }

    /** Called every client tick. */
    public static void tick() {
        if (active() && System.currentTimeMillis() > endsAt + GRACE_MS) finish("done");
    }

    /** Left the server, died or changed dimension. Being moved at the very end usually means it worked. */
    public static void interrupted() {
        if (active()) finish(System.currentTimeMillis() > endsAt - 3000 ? "done" : "cancel");
    }

    public static void teammateStarted(UUID uuid, String name, int color, int seconds) {
        teammates.remove(uuid);
        teammates.put(uuid, new Teammate(name, color, System.currentTimeMillis() + seconds * 1000L, seconds));
    }

    public static void teammateStopped(UUID uuid) {
        teammates.remove(uuid);
    }

    public static void clear() {
        teammates.clear();
    }

    public static void render(Gfx g) {
        if (teammates.isEmpty()) return;
        long now = System.currentTimeMillis();
        // A lost "done"/"cancel" (e.g. they disconnected) shouldn't leave a row stuck on screen.
        for (Iterator<Teammate> it = teammates.values().iterator(); it.hasNext(); ) {
            if (now > it.next().endsAt + 5000) it.remove();
        }
        Font font = Minecraft.getInstance().font;
        Config config = DuelsClient.config;
        int x = Hud.x(g, config.extractX, WIDTH);
        int y = Hud.y(g, config.extractY, ROW);
        boolean up = config.extractY > 0.5f;
        for (Teammate t : teammates.values()) {
            draw(g, font, x, y, t.name, t.color, Math.max(0, t.endsAt - now), t.total);
            y += up ? -ROW - 4 : ROW + 4;
        }
    }

    /** One row: "Name is extracting" + seconds left + a progress bar. Also used by the HUD editor. */
    static void draw(Gfx g, Font font, int x, int y, String name, int color, long leftMs, int totalSeconds) {
        float progress = 1f - Math.min(1f, leftMs / (totalSeconds * 1000f));
        g.fill(x + 2, y + 3, x + WIDTH + 2, y + ROW + 3, 0x70000000); // drop shadow
        g.fill(x, y, x + WIDTH, y + ROW, 0xF2141519);
        g.fill(x, y, x + WIDTH, y + 1, 0x26FFFFFF);
        int rgb = DuelsClient.rgb(color);
        g.fill(x, y, x + 3, y + ROW, 0xFF000000 | rgb);

        Component time = Component.literal(leftMs == 0 ? "Any second…" : (int) Math.ceil(leftMs / 1000.0) + "s");
        int timeW = font.width(time);
        g.text(font, Component.literal(name).getVisualOrderText(), x + 9, y + 6, 0xFFFFFFFF);
        // "extracting" only when it fits next to a long name
        if (font.width(name + " extracting") <= WIDTH - 24 - timeW) {
            g.text(font, Component.literal(" extracting").getVisualOrderText(), x + 9 + font.width(name), y + 6, 0xFF9096A2);
        }
        g.text(font, time.getVisualOrderText(), x + WIDTH - 8 - timeW, y + 6, 0xFFFC9C46);

        int barX = x + 9, barW = WIDTH - 17, barY = y + ROW - 8;
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF2A2E36);
        g.fill(barX, barY, barX + Math.round(barW * progress), barY + 3, 0xFF000000 | rgb);
    }
}
