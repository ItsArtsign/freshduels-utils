package net.freshsmp.duels;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/** Drag the extraction HUD and the alerts to where you want them. */
public class HudEditor extends Screen {
    private static final int NONE = 0, EXTRACTION = 1, ALERTS = 2;
    private static final int SNAP = 6;

    private final Screen parent;
    private final Notification sample = Notification.sample();
    private int dragging = NONE;
    private double grabX, grabY;

    public HudEditor(Screen parent) {
        super(Component.literal("Move HUD"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int y = height / 2 + 20;
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
            Config defaults = new Config();
            DuelsClient.config.extractX = defaults.extractX;
            DuelsClient.config.extractY = defaults.extractY;
            DuelsClient.config.alertsX = defaults.alertsX;
            DuelsClient.config.alertsY = defaults.alertsY;
            DuelsClient.config.save();
        }).bounds(width / 2 - 102, y, 100, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose()).bounds(width / 2 + 2, y, 100, 20).build());
    }

    //? if >=26.4 {
    @Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g) {
        super.extractRenderState(g);
        draw(new Gfx(g));
    }

    @Override
    public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0x66000000); // dim only: you need to see the game to place things
    }
    //?} else if >=26.1 {
    /*@Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        draw(new Gfx(g));
    }

    @Override
    public void extractBackground(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x66000000);
    }
    *///?} else {
    /*@Override
    public void render(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        draw(new Gfx(g));
    }

    @Override
    public void renderBackground(net.minecraft.client.gui.GuiGraphics g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, 0x66000000);
    }
    *///?}

    private void draw(Gfx g) {
        Component hint = Component.literal("Drag the boxes to move them");
        g.text(font, hint.getVisualOrderText(), (width - font.width(hint)) / 2, height / 2 - 4, 0xFFB4B9C2);

        int[] e = extractionBox(), a = alertsBox();
        Extraction.draw(g, font, e[0], e[1], "Teammate", 0xFC9C46, 18_000, 30);
        sample.draw(g, font, a[0], a[1], 1f);
        outline(g, dragging == EXTRACTION ? e : null);
        outline(g, dragging == ALERTS ? a : null);
    }

    private static void outline(Gfx g, int[] r) {
        if (r == null) return;
        int c = 0xFFFC9C46;
        g.fill(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1], c);
        g.fill(r[0] - 1, r[1] + r[3], r[0] + r[2] + 1, r[1] + r[3] + 1, c);
        g.fill(r[0] - 1, r[1], r[0], r[1] + r[3], c);
        g.fill(r[0] + r[2], r[1], r[0] + r[2] + 1, r[1] + r[3], c);
    }

    /** {x, y, w, h} */
    private int[] extractionBox() {
        Config c = DuelsClient.config;
        return new int[] {pos(c.extractX, Extraction.WIDTH, width), pos(c.extractY, Extraction.ROW, height), Extraction.WIDTH, Extraction.ROW};
    }

    private int[] alertsBox() {
        Config c = DuelsClient.config;
        int h = sample.height();
        return new int[] {pos(c.alertsX, Notification.WIDTH, width), pos(c.alertsY, h, height), Notification.WIDTH, h};
    }

    private static int pos(float fraction, int size, int screen) {
        return Math.round(Hud.clamp(fraction) * Math.max(0, screen - size));
    }

    private static boolean inside(int[] r, double x, double y) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        int[] e = extractionBox(), a = alertsBox();
        int[] hit = inside(e, event.x(), event.y()) ? e : inside(a, event.x(), event.y()) ? a : null;
        if (hit == null) return false;
        dragging = hit == e ? EXTRACTION : ALERTS;
        grabX = event.x() - hit[0];
        grabY = event.y() - hit[1];
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging == NONE) return super.mouseDragged(event, dx, dy);
        Config c = DuelsClient.config;
        int w = dragging == EXTRACTION ? Extraction.WIDTH : Notification.WIDTH;
        int h = dragging == EXTRACTION ? Extraction.ROW : sample.height();
        double x = event.x() - grabX, y = event.y() - grabY;
        if (Math.abs(x + w / 2.0 - width / 2.0) < SNAP) x = (width - w) / 2.0; // snap to the center line
        float fx = Hud.fraction(x, w, width), fy = Hud.fraction(y, h, height);
        if (dragging == EXTRACTION) {
            c.extractX = fx;
            c.extractY = fy;
        } else {
            c.alertsX = fx;
            c.alertsY = fy;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging != NONE) {
            dragging = NONE;
            DuelsClient.config.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        DuelsClient.config.save();
        DuelsClient.openScreen(parent);
    }
}
