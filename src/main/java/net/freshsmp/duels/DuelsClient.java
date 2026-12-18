package net.freshsmp.duels;

import com.mojang.blaze3d.platform.InputConstants;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//? if >=26.1 {
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
//?} else
/*import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;*/

public class DuelsClient implements ClientModInitializer {
    public static final String MOD_ID = "freshsmpduels";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    public static final int GLOW_COLOR = 0x55FF55;

    public static final Config config = Config.load();

    /** Team member UUID to rank. Empty until the registry confirms this account is linked. */
    private static volatile Map<UUID, String> team = Map.of();
    /** Dimension ID where protection applies; null means everywhere. Set by the registry. */
    private static volatile String ffaWorld;
    /** Whether we're connected to the registry's FFA server host (by name or resolved IP). */
    private static volatile boolean onFfaServer;
    private static volatile Component status = Component.literal("Not connected yet").withStyle(ChatFormatting.GRAY);

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
        KeyMapping toggle = register(new KeyMapping("key." + MOD_ID + ".toggle", InputConstants.KEY_G, category));
        KeyMapping openConfig = register(new KeyMapping("key." + MOD_ID + ".config", InputConstants.KEY_EQUALS, category));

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
        });

        // Re-check the license each time we join a server, so new teammates show up.
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            ServerData server = client.getCurrentServer();
            String host = server == null ? null : ServerAddress.parseString(server.ip).getHost();
            InetAddress remote = handler.getConnection().getRemoteAddress() instanceof InetSocketAddress address
                ? address.getAddress() : null;
            authenticate(host, remote);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onFfaServer = false);

        // Returning FAIL makes Fabric cancel the attack before the packet is sent or the hit is applied.
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (!level.isClientSide() || !config.protection || !isTeammate(entity)) return InteractionResult.PASS;
            String rank = team.get(entity.getUUID());
            actionBar(Component.literal("You can't hit " + entity.getName().getString()
                + (rank.isEmpty() ? "" : " (" + rank + ")") + ", they're on your team!").withStyle(ChatFormatting.RED));
            player.playSound(SoundEvents.NOTE_BLOCK_BASS.value(), 1f, 0.5f);
            return InteractionResult.FAIL;
        });
    }

    /** True for linked teammates while in the FFA world. Used by the attack check and the glow mixins. */
    public static boolean isTeammate(Entity entity) {
        if (!onFfaServer || !(entity instanceof Player) || !team.containsKey(entity.getUUID())) return false;
        Minecraft minecraft = Minecraft.getInstance();
        String world = ffaWorld;
        return world == null || (minecraft.level != null && minecraft.level.dimension().identifier().toString().equals(world));
    }

    public static boolean glowsGreen(Entity entity) {
        return config.glow && isTeammate(entity);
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

    /** @param host address typed in the server list; @param remote IP we actually connected to */
    private static void authenticate(String host, InetAddress remote) {
        CompletableFuture.runAsync(() -> {
            try {
                Registry.Result result = Registry.authenticate();
                team = result.team();
                ffaWorld = result.ffaWorld();
                onFfaServer = isHost(result.ffaHost(), host, remote);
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
