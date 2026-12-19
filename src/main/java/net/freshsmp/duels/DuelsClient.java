package net.freshsmp.duels;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;
//?} else {
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;
*///?}

public class DuelsClient implements ClientModInitializer {
    public static final String MOD_ID = "freshsmpduels";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final int DEFAULT_COLOR = 0x55FF55;
    private static final int ACCENT = 0xFC9C46;
    private static final double PING_RANGE = 160;

    public static final Config config = Config.load();

    /** Team members by UUID. Empty until the registry confirms this account is linked. */
    private static volatile Map<UUID, Registry.Member> team = Map.of();
    /** Dimension ID where protection applies; null means everywhere. Set by the registry. */
    private static volatile String ffaWorld;
    private static volatile String ffaHost;
    /** Whether we're connected to the registry's FFA server host (by name or resolved IP). */
    private static volatile boolean onFfaServer;
    private static volatile Component status = Component.literal("Not connected yet").withStyle(ChatFormatting.GRAY);

    // The Minecraft server we're on (client thread). serverKey is what teammates are matched on: IP:port.
    private static String host;
    private static InetAddress remote;
    private static String serverKey;
    private static boolean teamChat;
    private static long lastPing;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        KeyMapping toggle = register(new KeyMapping("key." + MOD_ID + ".toggle", InputConstants.KEY_G, category));
        KeyMapping openConfig = register(new KeyMapping("key." + MOD_ID + ".config", InputConstants.KEY_EQUALS, category));
        KeyMapping ping = register(new KeyMapping("key." + MOD_ID + ".ping",
            InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_MIDDLE, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggle.consumeClick()) {
                config.protection = !config.protection;
                config.save();
                actionBar(config.protection
                    ? Component.literal("Team protection ON").withStyle(ChatFormatting.GREEN)
                    : Component.literal("Team protection OFF").withStyle(ChatFormatting.RED));
            }
            while (openConfig.consumeClick()) {
                //? if >=26.2 {
                if (client.gui.screen() == null) openScreen(new ConfigScreen(null));
                //?} else
                /*if (client.screen == null) openScreen(new ConfigScreen(null));*/
            }
            while (ping.consumeClick()) ping(client);
        });

        //? if >=26.4 {
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "pings"), g -> Pings.render(new Gfx(g)));
        //?} else
        /*HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "pings"), (g, delta) -> Pings.render(new Gfx(g)));*/

        // /tc toggles team chat mode; /tc <message> sends one message to the team.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(literal("tc")
            .executes(ctx -> {
                teamChat = !teamChat;
                actionBar(teamChat
                    ? Component.literal("Team chat ON: your messages go to your team").withStyle(ChatFormatting.GOLD)
                    : Component.literal("Team chat OFF: your messages go to public chat").withStyle(ChatFormatting.GRAY));
                return 1;
            })
            .then(argument("message", StringArgumentType.greedyString()).executes(ctx -> {
                sendTeamChat(StringArgumentType.getString(ctx, "message"));
                return 1;
            }))));
        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!teamChat) return true;
            sendTeamChat(message);
            return false; // never let a team message leak into public chat
        });

        // Re-check the license each time we join a server, so new teammates show up.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ServerData server = client.getCurrentServer();
            host = server == null ? null : ServerAddress.parseString(server.ip).getHost();
            remote = null;
            serverKey = null;
            if (handler.getConnection().getRemoteAddress() instanceof InetSocketAddress address && address.getAddress() != null) {
                remote = address.getAddress();
                serverKey = remote.getHostAddress() + ":" + address.getPort();
            }
            authenticate();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            onFfaServer = false;
            serverKey = null;
            teamChat = false;
            Pings.clear();
            Live.presence(null);
        }));

        // Returning FAIL makes Fabric cancel the attack before the packet is sent or the hit is applied.
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide() || !config.protection || !isTeammate(entity)) return InteractionResult.PASS;
            String rank = team.get(entity.getUUID()).rank();
            actionBar(Component.literal("You can't hit " + entity.getName().getString()
                + (rank.isEmpty() ? "" : " (" + rank + ")") + ", they're on your team!").withStyle(ChatFormatting.RED));
            player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1f, 0.5f);
            return InteractionResult.FAIL;
        });
    }

    /** True for linked teammates while in the FFA world. Used by the attack check and the glow mixins. */
    public static boolean isTeammate(Entity entity) {
        if (!onFfaServer || !(entity instanceof Player) || !team.containsKey(entity.getUUID())) return false;
        String world = ffaWorld;
        return world == null || world.equals(currentDimension());
    }

    /** RGB glow color for a teammate, or -1 for no glow. */
    public static int glowColor(Entity entity) {
        return config.glow && isTeammate(entity) ? team.get(entity.getUUID()).color() : -1;
    }

    public static Component status() {
        return status;
    }

    public static void openScreen(Screen screen) {
        //? if >=26.2 {
        Minecraft.getInstance().setScreenAndShow(screen);
        //?} else
        /*Minecraft.getInstance().setScreen(screen);*/
    }

    private static KeyMapping register(KeyMapping key) {
        //? if >=26.1 {
        return KeyMappingHelper.registerKeyMapping(key);
        //?} else
        /*return KeyBindingHelper.registerKeyBinding(key);*/
    }

    private static String currentDimension() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level == null ? null : minecraft.level.dimension().identifier().toString();
    }

    private static void ping(Minecraft client) {
        if (client.player == null || client.level == null) return;
        long now = System.currentTimeMillis();
        if (now - lastPing < 1000) return;
        HitResult hit = client.player.pick(PING_RANGE, 1f, false);
        if (hit.getType() == HitResult.Type.MISS) {
            actionBar(Component.literal("Nothing to ping there").withStyle(ChatFormatting.GRAY));
            return;
        }
        lastPing = now;
        Vec3 pos = hit.getLocation();
        Registry.Member me = team.get(client.player.getUUID());
        Pings.add(client.player.getUUID(), client.player.getName().getString(), me == null ? DEFAULT_COLOR : me.color(), pos);
        client.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.6f, 1.6f);
        if (serverKey != null) Live.ping(currentDimension(), pos.x, pos.y, pos.z);
    }

    private static void sendTeamChat(String message) {
        if (!Live.connected()) {
            actionBar(Component.literal("Team chat is offline. Rejoin to reconnect.").withStyle(ChatFormatting.RED));
            return;
        }
        Live.chat(message);
    }

    /** Called on the client thread for every message from {@link Live}. */
    static void onLiveMessage(JsonObject m) {
        try {
            switch (m.get("t").getAsString()) {
                case "team" -> {
                    team = Registry.parseTeam(m.getAsJsonArray("team"));
                    ffaWorld = Registry.optString(m, "ffaWorld");
                    String newHost = Registry.optString(m, "ffaHost");
                    if (!java.util.Objects.equals(newHost, ffaHost)) {
                        ffaHost = newHost;
                        String typed = host;
                        InetAddress ip = remote;
                        CompletableFuture.runAsync(() -> onFfaServer = typed != null && isHost(newHost, typed, ip));
                    }
                }
                case "ping" -> {
                    if (!m.get("dim").getAsString().equals(currentDimension())) return;
                    String name = m.get("name").getAsString();
                    int color = m.get("color").getAsInt();
                    Vec3 pos = new Vec3(m.get("x").getAsDouble(), m.get("y").getAsDouble(), m.get("z").getAsDouble());
                    Pings.add(UUID.fromString(m.get("uuid").getAsString()), name, color, pos);
                    Minecraft minecraft = Minecraft.getInstance();
                    if (minecraft.player != null) {
                        minecraft.player.playSound(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8f, 1.2f);
                        if (config.notifyPing) {
                            int distance = (int) Math.round(minecraft.player.position().distanceTo(pos));
                            Notification.show(color, name + " pinged", distance + " blocks away");
                        }
                    }
                }
                case "join" -> {
                    if (config.notifyJoin) {
                        Notification.show(m.get("color").getAsInt(), "Teammate joined", m.get("name").getAsString() + " joined your server.");
                    }
                }
                case "leave" -> {
                    if (config.notifyLeave) {
                        Notification.show(0x9096A2, "Teammate left", m.get("name").getAsString() + " left your server.");
                    }
                }
                case "here" -> {
                    var here = m.getAsJsonArray("team");
                    if (config.notifyJoin && !here.isEmpty()) {
                        StringBuilder names = new StringBuilder();
                        for (var e : here) names.append(names.isEmpty() ? "" : ", ").append(e.getAsJsonObject().get("name").getAsString());
                        Notification.show(ACCENT, here.size() + (here.size() == 1 ? " teammate" : " teammates") + " online", names.toString());
                    }
                }
                case "chat" -> {
                    String rank = Registry.optString(m, "rank");
                    MutableComponent line = Component.literal("[Team] ").withStyle(ChatFormatting.GOLD);
                    if (rank != null) {
                        line.append(Component.literal("[" + rank + "] ")
                            .withStyle(s -> s.withColor(TextColor.fromRgb(m.get("color").getAsInt()))));
                    }
                    line.append(Component.literal(m.get("name").getAsString()).withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(": " + m.get("msg").getAsString()).withStyle(ChatFormatting.GRAY));
                    send(line, false);
                }
                case "error" -> actionBar(Component.literal(m.get("message").getAsString()).withStyle(ChatFormatting.RED));
                default -> {}
            }
        } catch (Exception e) {
            LOGGER.warn("Couldn't handle live message {}", m, e);
        }
    }

    /** Client thread: the live connection (re)opened, so tell it where we are. */
    static void onLiveConnected() {
        Live.presence(serverKey);
    }

    /** Client thread: the live token expired. */
    static void reauthenticate() {
        if (serverKey != null) authenticate();
    }

    private static void authenticate() {
        String typed = host;
        InetAddress ip = remote;
        CompletableFuture.runAsync(() -> {
            try {
                Registry.Result result = Registry.authenticate();
                team = result.team();
                ffaWorld = result.ffaWorld();
                ffaHost = result.ffaHost();
                onFfaServer = isHost(result.ffaHost(), typed, ip);
                Live.start(result.token());
                status = Component.literal("Licensed as " + result.name()).withStyle(ChatFormatting.GREEN);
                chat(Component.literal("Licensed as " + result.name() + ". Team protection is "
                    + (config.protection ? "ON" : "OFF") + ".").withStyle(ChatFormatting.GREEN));
            } catch (Registry.AuthException e) {
                team = Map.of();
                status = Component.literal(e.getMessage()).withStyle(ChatFormatting.RED);
                chat(status);
            }
        });
    }

    /** Blocking (DNS). True if ffaHost is null, matches the typed host, or resolves to the connected IP. */
    private static boolean isHost(String ffaHost, String host, InetAddress remote) {
        if (ffaHost == null || ffaHost.equalsIgnoreCase(host)) return true;
        if (remote == null) return false;
        try {
            for (InetAddress address : InetAddress.getAllByName(ffaHost)) {
                if (address.equals(remote)) return true;
            }
        } catch (Exception e) {
            LOGGER.warn("Couldn't resolve {}", ffaHost, e);
        }
        return false;
    }

    private static void chat(Component message) {
        send(Component.literal("[FreshSMP Duels] ").withStyle(ChatFormatting.GOLD).append(message), false);
    }

    private static void actionBar(Component message) {
        send(message, true);
    }

    /** Shows a message in chat or above the hotbar, from any thread. */
    private static void send(Component message, boolean actionBar) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.execute(() -> {
            if (minecraft.player == null) return;
            //? if >=26.1 {
            if (actionBar) minecraft.player.sendOverlayMessage(message);
            else minecraft.player.sendSystemMessage(message);
            //?} else
            /*minecraft.player.displayClientMessage(message, actionBar);*/
        });
    }
}
