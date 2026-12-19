package net.freshsmp.duels;

import java.net.URI;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

public class ConfigScreen extends Screen {
    private static final int COLUMN = 150;
    private static final int GAP = 10;

    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Component.literal("FreshSMP Duels"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config config = DuelsClient.config;
        int width = COLUMN * 2 + GAP;
        int left = (this.width - width) / 2, right = left + COLUMN + GAP;
        int top = Math.max(8, height / 2 - 100);

        addRenderableWidget(new StringWidget(left, top, width, 20, title, font));
        addRenderableWidget(new StringWidget(left, top + 18, width, 12, DuelsClient.status(), font));

        int y = top + 40;
        addRenderableWidget(new StringWidget(left, y, COLUMN, 12, Component.literal("General").withStyle(ChatFormatting.GRAY), font));
        int l = y + 14;
        l = toggle(left, l, "Team Protection", config.protection, v -> config.protection = v);
        l = toggle(left, l, "Teammate Glow", config.glow, v -> config.glow = v);
        l = toggle(left, l, "Discord Log", config.shareActivity, v -> config.shareActivity = v);
        l = toggle(left, l, "Update Alerts", config.notifyUpdates, v -> config.notifyUpdates = v);
        addRenderableWidget(Button.builder(Component.literal("Move HUD…"), button -> DuelsClient.openScreen(new HudEditor(this)))
            .bounds(left, l, COLUMN, 20)
            .build());
        l += 24;

        addRenderableWidget(new StringWidget(right, y, COLUMN, 12, Component.literal("Notifications").withStyle(ChatFormatting.GRAY), font));
        int r = y + 14;
        r = toggle(right, r, "Pings", config.notifyPing, v -> config.notifyPing = v);
        r = toggle(right, r, "Teammate Joins", config.notifyJoin, v -> config.notifyJoin = v);
        r = toggle(right, r, "Teammate Leaves", config.notifyLeave, v -> config.notifyLeave = v);
        r = toggle(right, r, "Teammate Deaths", config.notifyDeath, v -> config.notifyDeath = v);
        r = toggle(right, r, "Extractions", config.notifyExtract, v -> config.notifyExtract = v);

        y = Math.max(l, r) + 4;
        String latest = Updates.latest();
        Component version = latest != null
            ? Component.literal("Version " + latest + " is available (you have " + Updates.CURRENT + ")").withStyle(ChatFormatting.YELLOW)
            : Component.literal("Version " + Updates.CURRENT + (Updates.checked() ? ", up to date" : "")).withStyle(ChatFormatting.DARK_GRAY);
        addRenderableWidget(new StringWidget(left, y, width, 12, version, font));
        y += 16;

        if (latest != null) {
            // Opens the release page after vanilla's link confirmation; never downloads by itself.
            addRenderableWidget(Button.builder(Component.literal("Download " + latest), button -> openRelease())
                .bounds(left, y, COLUMN, 20)
                .build());
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(right, y, COLUMN, 20)
                .build());
        } else {
            addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(left, y, width, 20)
                .build());
        }
    }

    private void openRelease() {
        ConfirmLinkScreen.confirmLinkNow(this, URI.create(Updates.url()));
    }

    /** Adds an ON/OFF button that saves on change; returns the next row's y. */
    private int toggle(int x, int y, String label, boolean value, Consumer<Boolean> set) {
        addRenderableWidget(CycleButton.onOffBuilder(value).create(x, y, COLUMN, 20, Component.literal(label), (button, v) -> {
            set.accept(v);
            DuelsClient.config.save();
        }));
        return y + 24;
    }

    @Override
    public void onClose() {
        DuelsClient.openScreen(parent);
    }
}
