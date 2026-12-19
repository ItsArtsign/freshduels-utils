package net.freshsmp.duels;

import java.util.function.Consumer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.CommonComponents;

public class ConfigScreen extends Screen {
    private static final int WIDTH = 200;

    private final Screen parent;

    public ConfigScreen(Screen parent) {
        super(Component.literal("FreshSMP Duels"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config config = DuelsClient.config;
        int x = (width - WIDTH) / 2;
        int y = Math.max(8, height / 2 - 112);

        addRenderableWidget(new StringWidget(x, y, WIDTH, 20, title, font));
        addRenderableWidget(new StringWidget(x, y + 20, WIDTH, 12, DuelsClient.status(), font));

        y += 40;
        y = toggle(x, y, "Team Protection", config.protection, v -> config.protection = v);
        y = toggle(x, y, "Teammate Glow", config.glow, v -> config.glow = v);
        addRenderableWidget(new StringWidget(x, y + 2, WIDTH, 12, Component.literal("Notifications"), font));
        y += 16;
        y = toggle(x, y, "Pings", config.notifyPing, v -> config.notifyPing = v);
        y = toggle(x, y, "Teammate Joins", config.notifyJoin, v -> config.notifyJoin = v);
        y = toggle(x, y, "Teammate Leaves", config.notifyLeave, v -> config.notifyLeave = v);

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
            .bounds(x, y + 8, WIDTH, 20)
            .build());
    }

    /** Adds an ON/OFF button that saves on change; returns the next row's y. */
    private int toggle(int x, int y, String label, boolean value, Consumer<Boolean> set) {
        addRenderableWidget(CycleButton.onOffBuilder(value).create(x, y, WIDTH, 20, Component.literal(label), (button, v) -> {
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
