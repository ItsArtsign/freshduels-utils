package net.freshsmp.duels;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;

/** Talks to the FreshSMP Duels registry server: proves who we are, gets the team list. */
public final class Registry {
    // Override with -Dfreshsmpduels.api=https://... in the launcher's JVM arguments.
    private static final String API_URL = System.getProperty("freshsmpduels.api", "https://duels.artsign.dev");
    public static final URI WS_URI = URI.create(API_URL.replaceFirst("^http", "ws") + "/ws");

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Gson GSON = new Gson();
    private static final SecureRandom RANDOM = new SecureRandom();

    /** @param rank "" if none; @param color RGB glow color from the rank */
    public record Member(String name, String rank, int color) {}

    /**
     * @param token opens the live connection (see {@link Live})
     * @param ffaWorld dimension ID, or null for every dimension
     * @param ffaHost server hostname, or null for every server
     */
    public record Result(String name, String token, Map<UUID, Member> team, String ffaWorld, String ffaHost) {}

    /** Thrown with a message that is safe to show the player. */
    public static final class AuthException extends Exception {
        public AuthException(String message) {
            super(message);
        }
    }

    private Registry() {}

    /**
     * Blocking. Uses the same handshake as joining a Minecraft server: we tell Mojang we are
     * "joining" a random server id, then the registry asks Mojang to confirm it. The access
     * token never leaves this machine except to Mojang.
     */
    public static Result authenticate() throws AuthException {
        Minecraft minecraft = Minecraft.getInstance();
        User user = minecraft.getUser();
        byte[] bytes = new byte[20];
        RANDOM.nextBytes(bytes);
        String serverId = HexFormat.of().formatHex(bytes); // the registry requires exactly 40 hex chars

        try {
            minecraft.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), serverId);
        } catch (Exception e) {
            DuelsClient.LOGGER.warn("Mojang session join failed", e);
            throw new AuthException("Couldn't verify your Minecraft account with Mojang.");
        }

        JsonObject body = new JsonObject();
        body.addProperty("username", user.getName());
        body.addProperty("serverId", serverId);
        body.addProperty("log", DuelsClient.config.shareActivity);

        HttpResponse<String> response;
        try {
            response = HTTP.send(
                HttpRequest.newBuilder(URI.create(API_URL + "/auth"))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(GSON.toJson(body)))
                    .build(),
                HttpResponse.BodyHandlers.ofString()
            );
        } catch (Exception e) {
            DuelsClient.LOGGER.warn("Registry request failed", e);
            throw new AuthException("Couldn't reach the FreshSMP Duels server.");
        }

        JsonObject json;
        try {
            json = GSON.fromJson(response.body(), JsonObject.class);
        } catch (Exception e) {
            // A proxy error page (e.g. 502 while the server restarts) isn't JSON.
            throw new AuthException(response.statusCode() >= 500
                ? "Couldn't reach the FreshSMP Duels server."
                : "The FreshSMP Duels server sent an invalid response.");
        }
        if (response.statusCode() != 200) {
            throw new AuthException(json != null && json.has("message")
                ? json.get("message").getAsString()
                : "The FreshSMP Duels server returned an error (" + response.statusCode() + ").");
        }

        try {
            return new Result(json.get("name").getAsString(), json.get("token").getAsString(),
                parseTeam(json.getAsJsonArray("team")), optString(json, "ffaWorld"), optString(json, "ffaHost"));
        } catch (Exception e) {
            throw new AuthException("The FreshSMP Duels server sent an invalid response.");
        }
    }

    /** Throws on malformed input. */
    public static Map<UUID, Member> parseTeam(JsonArray array) {
        Map<UUID, Member> team = new HashMap<>();
        for (var element : array) {
            JsonObject m = element.getAsJsonObject();
            String rank = optString(m, "rank");
            team.put(UUID.fromString(m.get("uuid").getAsString()), new Member(
                m.get("name").getAsString(), rank == null ? "" : rank, m.has("color") ? m.get("color").getAsInt() : DuelsClient.DEFAULT_COLOR));
        }
        return Map.copyOf(team);
    }

    static String optString(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
    }
}
