package com.ruslan.glitch.client;

import com.ruslan.glitch.GlitchMod;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;

import java.util.Random;

/**
 * Жуткое главное меню: пустой тёмный коридор, в дальнем конце которого стоит тонкий силуэт.
 * Пока ты в меню, он подходит ближе, но только когда гаснет свет: каждые 20 секунд происходит короткое затемнение,
 * а когда свет возвращается, силуэт стоит ближе. Над коридором стелется туман, плавает пыль, редко мигает свет
 * и рвётся изображение. Вместо логотипа MINECRAFT написано GLITCH.exe.
 */
public final class TitleFx {
    private static final Identifier FIGURE = GlitchMod.id("textures/gui/title_figure.png");
    private static final Identifier LOGO = GlitchMod.id("textures/gui/title_logo.png");
    private static final Identifier FOG = GlitchMod.id("textures/gui/title_fog.png");
    private static final Identifier VIGNETTE = GlitchMod.id("textures/gui/title_vignette.png");
    private static final Identifier BG = Identifier.of("minecraft", "textures/gui/title/background/panorama_overlay.png");
    private static final int FIG_W = 220, FIG_H = 640;
    private static final long STAGE_MS = 20000;
    private static final String[] WHISPERS = {"closer", "behind you", "don't turn on the light", "you left the door open", "found you", "hello?", "wake up"};
    private static long start = -1;

    private TitleFx() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof TitleScreen) {
                ScreenEvents.afterRender(screen).register((s, ctx, mouseX, mouseY, tickDelta) -> render(ctx, s.width, s.height));
            }
        });
    }

    /** Закрывает ванильный логотип куском собственного фона и рисует свой логотип с подписью "не отвечает". */
    private static void drawLogo(DrawContext ctx, int w, int h, long t) {
        int rx = w / 2 - 155, ry = 18, rw = 310, rh = 96;
        float u = rx * 1280f / w, v = ry * 720f / h;
        ctx.drawTexture(BG, rx, ry, rw, rh, u, v, Math.max(1, Math.round(rw * 1280f / w)), Math.max(1, Math.round(rh * 720f / h)), 1280, 720);
        Random lr = new Random(t / 130);
        if (lr.nextInt(100) < 5) return; // иногда логотип мигает и пропадает на мгновение
        float alpha = lr.nextInt(100) < 18 ? 0.55f : 0.95f;
        ctx.setShaderColor(1f, 1f, 1f, alpha);
        ctx.drawTexture(LOGO, rx, 26, 310, 62, 0f, 0f, 640, 128, 640, 128);
        if ((t % 33000) < 220) { // во время разрыва изображения логотип тоже "съезжает"
            Random tr = new Random(t / 55);
            for (int i = 0; i < 3; i++) {
                int sy = 128 * i / 3 + tr.nextInt(30), sh = 5 + tr.nextInt(12), shift = tr.nextInt(25) - 12;
                ctx.drawTexture(LOGO, rx + shift, 26 + sy / 2, 310, Math.max(1, sh / 2), 0f, (float) sy, 640, sh, 640, 128);
            }
        }
        ctx.setShaderColor(1f, 1f, 1f, 1f);
        if ((t / 900) % 3 != 2) {
            var tr = MinecraftClient.getInstance().textRenderer;
            String s = "GLITCH.exe has stopped responding";
            ctx.drawText(tr, s, w / 2 - tr.getWidth(s) / 2, 94, 0x66B0B0B0, false);
        }
    }

    private static void drawFog(DrawContext ctx, int w, int h, long t) {
        int tileA = w, offA = (int) ((t * 0.008) % tileA);
        ctx.setShaderColor(1f, 1f, 1f, 0.55f);
        for (int k = -1; k <= 1; k++) ctx.drawTexture(FOG, k * tileA - offA, (int) (h * 0.50f), tileA, (int) (h * 0.5f), 0f, 0f, 512, 128, 512, 128);
        int tileB = (int) (w * 1.4f), offB = (int) ((t * 0.014) % tileB);
        ctx.setShaderColor(1f, 1f, 1f, 0.38f);
        for (int k = -1; k <= 1; k++) ctx.drawTexture(FOG, k * tileB + offB, (int) (h * 0.60f), tileB, (int) (h * 0.4f), 0f, 0f, 512, 128, 512, 128);
        ctx.setShaderColor(1f, 1f, 1f, 1f);
    }

    /** Силуэт в конце коридора. Каждые 20 секунд после затемнения он стоит чуть ближе. */
    private static void drawFigure(DrawContext ctx, int w, int h, long t) {
        int level = (int) Math.min(6, t / STAGE_MS);
        float creep = level < 6 ? (t % STAGE_MS) / (float) STAGE_MS * 0.01f : 0f;
        float vpx = w * 0.24f, vpy = h * 0.50f;
        float fh = h * (0.20f + level * 0.115f + creep);
        float fw = fh * FIG_W / FIG_H;
        float x = vpx + level * w * 0.012f + (float) Math.sin(t / 1300.0) * 1.5f - fw / 2f;
        float y = vpy - 0.11f * fh;
        float alpha = 0.55f + 0.4f * level / 6f;
        if (new Random(t / 170).nextInt(100) < 6) alpha *= 0.35f; // подрагивает
        ctx.setShaderColor(1f, 1f, 1f, alpha);
        ctx.drawTexture(FIGURE, (int) x, (int) y, (int) fw, (int) fh, 0f, 0f, FIG_W, FIG_H, FIG_W, FIG_H);
        ctx.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void render(DrawContext ctx, int w, int h) {
        long now = Util.getMeasuringTimeMs();
        if (start < 0) start = now;
        long t = now - start;

        drawLogo(ctx, w, h, t);
        drawFigure(ctx, w, h, t);
        drawFog(ctx, w, h, t);

        for (int i = 0; i < 30; i++) { // пыль, медленно падающая в воздухе
            int x = (int) ((i * 977L + (long) (t * 0.004 * (1 + i % 3))) % w);
            int y = (int) ((i * 613L + (long) (t * 0.012 * (1 + i % 2))) % h);
            ctx.fill(x, y, x + 1, y + 1, 0x38FFFFFF);
        }

        long fm = t % 11000; // мигание света: два быстрых затемнения
        if (fm < 360 && (fm / 60) % 2 == 0) ctx.fill(0, 0, w, h, 0xA0000000);

        if ((t % 33000) < 220) { // раз в полминуты изображение рвётся горизонтальными полосами
            Random tr = new Random(t / 55);
            for (int i = 0; i < 5; i++) {
                int sy = tr.nextInt(Math.max(1, h - 40)), sh = 6 + tr.nextInt(24), shift = tr.nextInt(61) - 30;
                ctx.drawTexture(BG, shift, sy, w, sh, 0f, sy * 720f / h, 1280, Math.max(1, Math.round(sh * 720f / h)), 1280, 720);
            }
        }

        long wm = t % 9000; // редкий шёпот у пола
        Random wr = new Random(t / 9000 * 31L);
        if (wr.nextInt(100) < 30 && wm > 800 && wm < 3200) {
            int a = (int) Math.min(120, Math.min(wm - 800, 3200 - wm) / 8);
            String s = WHISPERS[wr.nextInt(WHISPERS.length)];
            ctx.drawText(MinecraftClient.getInstance().textRenderer, s, (int) (w * 0.06f) + wr.nextInt(Math.max(1, w / 3)),
                    (int) (h * 0.70f) + wr.nextInt(Math.max(1, h / 5)), (a << 24) | 0xB4C8C8, false);
        }

        ctx.setShaderColor(1f, 1f, 1f, 0.85f + 0.15f * (float) Math.sin(t / 1700.0)); // виньетка "дышит"
        ctx.drawTexture(VIGNETTE, 0, 0, w, h, 0f, 0f, 256, 144, 256, 144);
        ctx.setShaderColor(1f, 1f, 1f, 1f);

        if (t >= STAGE_MS && t <= 6 * STAGE_MS + 600) { // затемнение: в темноте он подходит ближе
            long m = t % STAGE_MS;
            if (m < 420 && (m < 120 || (m >= 200 && m < 300))) ctx.fill(0, 0, w, h, 0xFF000000);
        }
    }
}
