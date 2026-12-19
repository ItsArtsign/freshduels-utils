package net.freshsmp.duels;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.loader.api.FabricLoader;

/** Checks GitHub once per launch for a newer release. Only tells the player; it never downloads anything. */
public final class Updates {
    private static final URI LATEST = URI.create("https://api.github.com/repos/ItsArtsign/freshduels-utils/releases/latest");
    public static final String RELEASES = "https://github.com/ItsArtsign/freshduels-utils/releases/latest";

    /** Our version without the "+mc" suffix, e.g. "1.2.0". */
    public static final String CURRENT = FabricLoader.getInstance().getModContainer(DuelsClient.MOD_ID)
        .map(c -> c.getMetadata().getVersion().getFriendlyString().split("\\+")[0]).orElse("0");

    /** Newer version tag, or null when up to date or not checked yet. */
    private static volatile String latest;
    private static volatile String url = RELEASES;
    private static volatile boolean checked;

    private Updates() {}

    public static void check() {
        CompletableFuture.runAsync(() -> {
            try {
                HttpResponse<String> res = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build().send(
                    HttpRequest.newBuilder(LATEST)
                        .timeout(Duration.ofSeconds(10))
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "freshsmpduels/" + CURRENT)
                        .build(),
                    HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() != 200) return;
                JsonObject json = new Gson().fromJson(res.body(), JsonObject.class);
                String tag = json.get("tag_name").getAsString().replaceFirst("^v", "");
                if (newer(tag, CURRENT)) {
                    latest = tag;
                    // Only ever link to our own repo's release page.
                    String page = json.get("html_url").getAsString();
                    if (page.startsWith("https://github.com/ItsArtsign/freshduels-utils/")) url = page;
                }
                checked = true;
            } catch (Exception e) {
                DuelsClient.LOGGER.info("Update check failed: {}", e.toString());
            }
        });
    }

    public static String latest() {
        return latest;
    }

    public static boolean checked() {
        return checked;
    }

    public static String url() {
        return url;
    }

    /** Numeric dotted-version compare: "1.10.0" > "1.9.2". Non-numeric parts count as 0. */
    static boolean newer(String a, String b) {
        String[] x = a.split("\\."), y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? num(x[i]) : 0, q = i < y.length ? num(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }

    private static int num(String s) {
        try {
            return Integer.parseInt(s.replaceAll("\\D.*", ""));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
