package net.freshsmp.duels;

import com.google.gson.Gson;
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

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Gson GSON = new Gson();
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * @param team member UUID to rank ("" if none)
     * @param ffaWorld dimension ID, or null for every dimension
     * @param ffaHost server hostname, or null for every server
     */
    public record Result(String name, Map<UUID, String> team, String ffaWorld, String ffaHost) {}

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
            throw new AuthException("The FreshSMP Duels server sent an invalid response.");
        }
        if (response.statusCode() != 200) {
            throw new AuthException(json != null && json.has("message")
                ? json.get("message").getAsString()
                : "The FreshSMP Duels server returned an error (" + response.statusCode() + ").");
        }

        try {
            Map<UUID, String> team = new HashMap<>();
            for (var element : json.getAsJsonArray("team")) {
                JsonObject member = element.getAsJsonObject();
                team.put(UUID.fromString(member.get("uuid").getAsString()),
                    member.has("rank") && !member.get("rank").isJsonNull() ? member.get("rank").getAsString() : "");
            }
            return new Result(json.get("name").getAsString(), Map.copyOf(team), optString(json, "ffaWorld"), optString(json, "ffaHost"));
        } catch (Exception e) {
            throw new AuthException("The FreshSMP Duels server sent an invalid response.");
        }
    }

    private static String optString(JsonObject json, String key) {
        return json.has(key) && !json.get(key).isJsonNull() ? json.get(key).getAsString() : null;
    }
}
