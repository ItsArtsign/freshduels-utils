package net.freshsmp.duels;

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
        int y = height / 4;

        addRenderableWidget(new StringWidget(x, y, WIDTH, 20, title, font));
        addRenderableWidget(new StringWidget(x, y + 20, WIDTH, 12, DuelsClient.status(), font));

        addRenderableWidget(CycleButton.onOffBuilder(config.protection)
            .create(x, y + 40, WIDTH, 20, Component.literal("Team Protection"), (button, value) -> {
                config.protection = value;
                config.save();
            }));
        addRenderableWidget(CycleButton.onOffBuilder(config.glow)
            .create(x, y + 64, WIDTH, 20, Component.literal("Teammate Glow"), (button, value) -> {
                config.glow = value;
                config.save();
            }));

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
            .bounds(x, y + 100, WIDTH, 20)
            .build());
    }

    @Override
    public void onClose() {
        DuelsClient.openScreen(parent);
    }
}
