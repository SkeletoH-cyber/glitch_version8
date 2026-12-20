package com.ruslan.glitch.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Предупреждение при запуске игры: вспышки, громкие звуки, скримеры. */
public class WarningScreen extends Screen {
    private final Screen parent;

    public WarningScreen(Screen parent) {
        super(Text.literal("Warning"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = this.width / 2;
        this.addDrawableChild(ButtonWidget.builder(Text.literal("I understand. Continue"), b -> this.client.setScreen(parent))
                .dimensions(cx - 100, this.height - 72, 200, 20).build());
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Quit game"), b -> this.client.scheduleStop())
                .dimensions(cx - 100, this.height - 46, 200, 20).build());
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void renderBackground(DrawContext ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, this.width, this.height, 0xFF000000);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        int cx = this.width / 2;
        int y = Math.max(12, this.height / 2 - 96);
        ctx.drawCenteredTextWithShadow(this.textRenderer, "! ! !   W A R N I N G   ! ! !", cx, y, 0xFFFF3030);
        String[] lines = {
                "This mod is a horror experience.",
                "",
                "It contains sudden flashing lights, loud sounds,",
                "screen shaking, jumpscares and disturbing imagery.",
                "",
                "It may not be suitable for people with photosensitive epilepsy,",
                "for people prone to anxiety, or for young children.",
                "",
                "Lower your volume and play in a lit room if you need to.",
                "",
                "Recommended: play this world with render distance 5 chunks.",
                "It will be set automatically when you join a world.",
                "",
                "Play at your own risk."
        };
        for (int i = 0; i < lines.length; i++) {
            ctx.drawCenteredTextWithShadow(this.textRenderer, lines[i], cx, y + 22 + i * 12, 0xFFDDDDDD);
        }
    }
}
