package net.freshsmp.duels;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/**
 * Tracks our own /extract countdown from the server's messages, draws its progress on the HUD and
 * shares it with the team. The server sends (on play.freshsmp.fun):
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

    // Client thread only.
    private static long endsAt;
    private static int total;
    private static Vec3 pos;
    private static String dim;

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

    /** Ends the extraction and tells the team; no-op when none is running. */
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

    public static void render(Gfx g) {
        if (!active()) return;
        Minecraft minecraft = Minecraft.getInstance();
        long left = Math.max(0, endsAt - System.currentTimeMillis());
        float progress = 1f - Math.min(1f, left / (total * 1000f));

        int w = 182, h = 26;
        int x = (g.width() - w) / 2, y = 22;
        g.fill(x + 2, y + 3, x + w + 2, y + h + 3, 0x70000000); // drop shadow
        g.fill(x, y, x + w, y + h, 0xF2141519);
        g.fill(x, y, x + w, y + 1, 0x26FFFFFF);
        g.fill(x, y, x + 3, y + h, 0xFFFC9C46);

        Component title = Component.literal("Extracting");
        Component time = Component.literal(left == 0 ? "Finishing…" : (int) Math.ceil(left / 1000.0) + "s");
        g.text(minecraft.font, title.getVisualOrderText(), x + 9, y + 5, 0xFFFFFFFF);
        g.text(minecraft.font, time.getVisualOrderText(), x + w - 7 - minecraft.font.width(time), y + 5, 0xFFFC9C46);

        int barX = x + 9, barW = w - 16, barY = y + h - 7;
        g.fill(barX, barY, barX + barW, barY + 3, 0xFF2A2E36);
        g.fill(barX, barY, barX + Math.round(barW * progress), barY + 3, 0xFFFC9C46);
    }
}
