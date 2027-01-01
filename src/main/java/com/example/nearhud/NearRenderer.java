package com.example.nearhud;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

public final class NearRenderer {
    private static final int CORNER_SS = 8;
    private static final Identifier[] CORNER_IDS = {
            Identifier.of("nearhud", "c_tl"),
            Identifier.of("nearhud", "c_tr"),
            Identifier.of("nearhud", "c_bl"),
            Identifier.of("nearhud", "c_br")
    };
    private static final NativeImageBackedTexture[] CORNERS = new NativeImageBackedTexture[4];
    private static int cachedRadius = -1;

    private NearRenderer() {}

    public static void drawRoundedBox(
            MinecraftClient client,
            DrawContext ctx,
            int x,
            int y,
            int w,
            int h,
            int radius,
            int fillArgb,
            int borderArgb
    ) {
        int r = Math.max(2, Math.min(radius, Math.min(w, h) / 2));
        ensureCorners(client, r);

        ctx.fill(x + r, y, x + w - r, y + h, fillArgb);
        ctx.fill(x, y + r, x + r, y + h - r, fillArgb);
        ctx.fill(x + w - r, y + r, x + w, y + h - r, fillArgb);

        ctx.fill(x + r, y, x + w - r, y + 1, borderArgb);
        ctx.fill(x + r, y + h - 1, x + w - r, y + h, borderArgb);
        ctx.fill(x, y + r, x + 1, y + h - r, borderArgb);
        ctx.fill(x + w - 1, y + r, x + w, y + h - r, borderArgb);

        drawCorner(ctx, 0, x, y, r, fillArgb);
        drawCorner(ctx, 1, x + w - r, y, r, fillArgb);
        drawCorner(ctx, 2, x, y + h - r, r, fillArgb);
        drawCorner(ctx, 3, x + w - r, y + h - r, r, fillArgb);
    }

    private static void drawCorner(DrawContext ctx, int idx, int x, int y, int r, int argb) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, CORNER_IDS[idx], x, y, 0.0F, 0.0F, r, r, r, r, argb);
    }

    private static void ensureCorners(MinecraftClient client, int r) {
        if (cachedRadius == r && CORNERS[0] != null) return;
        cachedRadius = r;
        int size = r * CORNER_SS;
        for (int c = 0; c < 4; c++) {
            if (CORNERS[c] != null) CORNERS[c].close();
            NativeImage img = new NativeImage(size, size, true);
            float cx = (c == 0 || c == 2) ? r : 0.0F;
            float cy = (c == 0 || c == 1) ? r : 0.0F;
            for (int py = 0; py < size; py++) {
                float fy = (py + 0.5F) / CORNER_SS;
                for (int px = 0; px < size; px++) {
                    float fx = (px + 0.5F) / CORNER_SS;
                    float dist = (float) Math.hypot(fx - cx, fy - cy);
                    float alpha = Math.max(0.0F, Math.min(1.0F, 0.5F - (dist - r) * CORNER_SS * 0.5F));
                    int a = Math.round(alpha * 255.0F);
                    img.setColorArgb(px, py, (a << 24) | 0xFFFFFF);
                }
            }
            CORNERS[c] = new NativeImageBackedTexture(() -> "nearhud_corner", img);
            client.getTextureManager().registerTexture(CORNER_IDS[c], CORNERS[c]);
        }
    }
}
