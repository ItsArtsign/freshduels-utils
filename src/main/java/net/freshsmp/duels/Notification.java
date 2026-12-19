package net.freshsmp.duels;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Top-right toast: dark panel with a drop shadow, a colored strip on the left, a title and wrapped text. */
public final class Notification implements Toast {
    private static final int WIDTH = 170;
    private static final int TEXT_X = 11;
    private static final long DURATION_MS = 5000;

    private final int color;
    private final Component title;
    private final List<FormattedCharSequence> lines;
    private Visibility visibility = Visibility.SHOW;

    private Notification(int color, Component title, Component text) {
        this.color = color;
        this.title = title;
        this.lines = Minecraft.getInstance().font.split(text, WIDTH - TEXT_X - 6);
    }

    /** Shows a notification. Call on the client thread. */
    public static void show(int rgb, String title, String text) {
        Notification toast = new Notification(rgb, Component.literal(title), Component.literal(text));
        //? if >=26.2 {
        Minecraft.getInstance().gui.toastManager().addToast(toast);
        //?} else
        /*Minecraft.getInstance().getToastManager().addToast(toast);*/
    }

    @Override
    public Visibility getWantedVisibility() {
        return visibility;
    }

    @Override
    public void update(ToastManager manager, long visibleFor) {
        if (visibleFor >= DURATION_MS) visibility = Visibility.HIDE;
    }

    @Override
    public int width() {
        return WIDTH;
    }

    @Override
    public int height() {
        return Math.max(32, 22 + lines.size() * 10);
    }

    //? if >=26.1 {
    @Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor graphics, Font font, long time) {
        draw(new Gfx(graphics), font);
    }
    //?} else {
    /*@Override
    public void render(net.minecraft.client.gui.GuiGraphics graphics, Font font, long time) {
        draw(new Gfx(graphics), font);
    }
    *///?}

    private void draw(Gfx g, Font font) {
        int h = height();
        g.fill(3, 4, WIDTH + 3, h + 4, 0x70000000); // drop shadow
        g.fill(0, 0, WIDTH, h, 0xF2141519); // panel
        g.fill(0, 0, WIDTH, 1, 0x26FFFFFF); // top highlight
        g.fill(0, h - 1, WIDTH, h, 0x80000000); // bottom edge
        g.fill(0, 0, 3, h, 0xFF000000 | DuelsClient.rgb(color)); // side color
        g.text(font, title.getVisualOrderText(), TEXT_X, 7, 0xFFFFFFFF);
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), TEXT_X, 19 + i * 10, 0xFFB4B9C2);
        }
    }
}
