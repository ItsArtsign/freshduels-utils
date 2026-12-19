package net.freshsmp.duels;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.net.http.WebSocketHandshakeException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;

/**
 * Live connection to the registry: pings, team chat, teammate join/leave and team updates.
 * Reconnects with backoff; an expired token triggers a fresh login.
 */
public final class Live implements WebSocket.Listener {
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private static final Gson GSON = new Gson();

    private static String token;
    private static WebSocket socket;
    private static int attempt;
    private static CompletableFuture<?> sendQueue = CompletableFuture.completedFuture(null);

    private final StringBuilder buffer = new StringBuilder();

    private Live() {}

    /** (Re)connects with a token from /auth. */
    public static synchronized void start(String newToken) {
        token = newToken;
        attempt = 0;
        connect();
    }

    public static synchronized boolean connected() {
        return socket != null;
    }

    private static synchronized void connect() {
        if (socket != null) socket.abort(); // its onClose is ignored below since it's no longer `socket`
        socket = null;
        String using = token;
        HTTP.newWebSocketBuilder()
            .header("Authorization", "Bearer " + using)
            .connectTimeout(Duration.ofSeconds(10))
            .buildAsync(Registry.WS_URI, new Live())
            .whenComplete((ws, error) -> {
                synchronized (Live.class) {
                    if (!using.equals(token)) {
                        if (ws != null) ws.abort(); // superseded by a newer start()
                        return;
                    }
                    if (error == null) {
                        socket = ws;
                        attempt = 0;
                        Minecraft.getInstance().execute(DuelsClient::onLiveConnected);
                    } else if ((error instanceof CompletionException ? error.getCause() : error) instanceof WebSocketHandshakeException e
                        && e.getResponse().statusCode() == 401) {
                        DuelsClient.LOGGER.info("Live session expired, logging in again");
                        Minecraft.getInstance().execute(DuelsClient::reauthenticate);
                    } else {
                        DuelsClient.LOGGER.warn("Live connection failed: {}", error.toString());
                        retryLater();
                    }
                }
            });
    }

    private static void retryLater() {
        long delay = Math.min(60, 5L << Math.min(attempt++, 4));
        String using = token;
        CompletableFuture.delayedExecutor(delay, TimeUnit.SECONDS).execute(() -> {
            synchronized (Live.class) {
                if (using.equals(token) && socket == null) connect();
            }
        });
    }

    /** Sends a message; dropped if not connected. Sends are chained, as Java's WebSocket allows one at a time. */
    public static synchronized void send(JsonObject message) {
        WebSocket ws = socket;
        if (ws == null) return;
        String text = GSON.toJson(message);
        sendQueue = sendQueue.handle((v, e) -> null).thenCompose(v -> ws.sendText(text, true));
    }

    public static void presence(String server) {
        JsonObject m = new JsonObject();
        m.addProperty("t", "presence");
        m.addProperty("server", server);
        send(m);
    }

    public static void ping(String dim, double x, double y, double z) {
        JsonObject m = new JsonObject();
        m.addProperty("t", "ping");
        m.addProperty("dim", dim);
        m.addProperty("x", x);
        m.addProperty("y", y);
        m.addProperty("z", z);
        send(m);
    }

    public static void death(String dim, net.minecraft.world.phys.Vec3 pos) {
        JsonObject m = new JsonObject();
        m.addProperty("t", "death");
        m.addProperty("dim", dim);
        m.addProperty("x", pos.x);
        m.addProperty("y", pos.y);
        m.addProperty("z", pos.z);
        send(m);
    }

    /** @param state start, cancel or done */
    public static void extract(String state, String dim, net.minecraft.world.phys.Vec3 pos, int seconds) {
        JsonObject m = new JsonObject();
        m.addProperty("t", "extract");
        m.addProperty("state", state);
        m.addProperty("dim", dim);
        m.addProperty("x", pos.x);
        m.addProperty("y", pos.y);
        m.addProperty("z", pos.z);
        m.addProperty("secs", seconds);
        m.addProperty("log", DuelsClient.config.shareActivity);
        send(m);
    }

    public static void chat(String text) {
        JsonObject m = new JsonObject();
        m.addProperty("t", "chat");
        m.addProperty("msg", text);
        send(m);
    }

    @Override
    public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
        buffer.append(data);
        if (last) {
            String text = buffer.toString();
            buffer.setLength(0);
            try {
                JsonObject message = GSON.fromJson(text, JsonObject.class);
                Minecraft.getInstance().execute(() -> DuelsClient.onLiveMessage(message));
            } catch (Exception e) {
                DuelsClient.LOGGER.warn("Bad live message", e);
            }
        }
        ws.request(1);
        return null;
    }

    @Override
    public CompletionStage<?> onClose(WebSocket ws, int code, String reason) {
        dropped(ws, code + " " + reason);
        return null;
    }

    @Override
    public void onError(WebSocket ws, Throwable error) {
        dropped(ws, error.toString());
    }

    private static void dropped(WebSocket ws, String why) {
        synchronized (Live.class) {
            if (ws != socket) return; // an old connection we replaced
            socket = null;
            DuelsClient.LOGGER.info("Live connection closed: {}", why);
            retryLater();
        }
    }
}
