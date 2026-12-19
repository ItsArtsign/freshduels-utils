package net.freshsmp.duels;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;

/** Active pings, drawn on the HUD as a marker with name and distance, visible through walls. */
public final class Pings {
    private static final long LIFETIME_MS = 8000;
    private static final long FADE_MS = 2000;

    /** @param countdownEnd when > 0, the label shows the seconds left until then (extractions) */
    private record Ping(String name, int color, Vec3 pos, long created, long lifetime, long countdownEnd) {}

    // One ping per player; a new one replaces their old one. Client thread only.
    private static final Map<UUID, Ping> active = new LinkedHashMap<>();

    private Pings() {}

    public static void add(UUID from, String name, int rgb, Vec3 pos) {
        add(from, name, rgb, pos, LIFETIME_MS, 0);
    }

    /** @param color RGB or {@link DuelsClient#RAINBOW} */
    public static void add(UUID from, String label, int color, Vec3 pos, long lifetimeMs, long countdownEnd) {
        active.remove(from); // re-insert so the newest draws on top
        active.put(from, new Ping(label, color, pos, System.currentTimeMillis(), lifetimeMs, countdownEnd));
    }

    public static void remove(UUID from) {
        active.remove(from);
    }

    public static void clear() {
        active.clear();
    }

    public static void render(Gfx g) {
        Minecraft minecraft = Minecraft.getInstance();
        if (active.isEmpty() || minecraft.player == null) return;
        long now = System.currentTimeMillis();
        Camera camera = camera(minecraft);
        double focal = (g.height() / 2.0) / Math.tan(Math.toRadians(minecraft.options.fov().get()) / 2);

        for (Iterator<Ping> it = active.values().iterator(); it.hasNext(); ) {
            Ping ping = it.next();
            long age = now - ping.created;
            if (age > ping.lifetime) {
                it.remove();
                continue;
            }
            int alpha = age < ping.lifetime - FADE_MS ? 255 : (int) (255 * (ping.lifetime - age) / FADE_MS);
            if (alpha < 8) continue; // the font renderer treats near-zero alpha as opaque
            int[] xy = project(camera, ping.pos, g.width(), g.height(), focal);
            int distance = (int) Math.round(minecraft.player.position().distanceTo(ping.pos));
            draw(g, minecraft, xy[0], xy[1], ping, distance, alpha);
        }
    }

    /** World position to GUI coordinates. Off-screen and behind-camera pings stick to the screen edge. */
    static int[] project(Camera camera, Vec3 pos, int width, int height, double focal) {
        Vec3 cam = camera.position();
        double yaw = Math.toRadians(camera.yRot());
        double pitch = Math.toRadians(camera.xRot());
        double dx = pos.x - cam.x, dy = pos.y - cam.y, dz = pos.z - cam.z;

        // Camera basis in Minecraft's axes (yaw 0 faces +Z, yaw grows clockwise).
        double fx = -Math.sin(yaw) * Math.cos(pitch), fy = -Math.sin(pitch), fz = Math.cos(yaw) * Math.cos(pitch);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double ux = -rz * fy, uy = rz * fx - rx * fz, uz = rx * fy; // up = right x forward

        double cx = dx * rx + dz * rz;
        double cy = dx * ux + dy * uy + dz * uz;
        double cz = dx * fx + dy * fy + dz * fz;

        double sx, sy;
        if (cz > 0.1) {
            sx = width / 2.0 + cx / cz * focal;
            sy = height / 2.0 - cy / cz * focal;
        } else {
            // Behind us: push it to the edge in the direction it lies.
            double len = Math.max(1e-6, Math.hypot(cx, cy));
            sx = width / 2.0 + cx / len * width;
            sy = height / 2.0 - cy / len * height;
        }
        int margin = 10;
        return new int[] {
            (int) Math.max(margin, Math.min(width - margin, sx)),
            (int) Math.max(margin + 12, Math.min(height - margin, sy)),
        };
    }

    private static void draw(Gfx g, Minecraft minecraft, int x, int y, Ping ping, int distance, int alpha) {
        int a = alpha << 24;
        g.fill(x - 4, y - 4 + 1, x + 5, y + 5 + 1, (alpha / 2) << 24); // shadow
        g.fill(x - 4, y - 4, x + 5, y + 5, a | 0x101010);
        g.fill(x - 3, y - 3, x + 4, y + 4, a | DuelsClient.rgb(ping.color));
        g.fill(x, y - 1, x + 1, y + 2, a | 0xFFFFFF); // center dot

        String countdown = ping.countdownEnd > 0
            ? " " + Math.max(0, (ping.countdownEnd - System.currentTimeMillis() + 999) / 1000) + "s" : "";
        Component label = Component.literal(ping.name + countdown + " " + distance + "m");
        int w = minecraft.font.width(label);
        g.fill(x - w / 2 - 3, y - 19, x + w / 2 + 4, y - 7, (alpha * 3 / 5) << 24);
        g.text(minecraft.font, label.getVisualOrderText(), x - w / 2, y - 17, a | 0xFFFFFF);
    }

    static Camera camera(Minecraft minecraft) {
        //? if >=26.2 {
        return minecraft.gameRenderer.mainCamera();
        //?} else
        /*return minecraft.gameRenderer.getMainCamera();*/
    }
}
