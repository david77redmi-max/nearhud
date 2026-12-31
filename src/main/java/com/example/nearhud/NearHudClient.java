package com.example.nearhud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

public class NearHudClient implements ClientModInitializer {
    private static final int MIN_DISTANCE = 1, MAX_DISTANCE_LIMIT = 100;
    private static final int MIN_PLAYERS = 1, MAX_PLAYERS_LIMIT = 50;
    private static final int PAD_X = 9, PAD_Y = 6, HEADER_H = 13, ROW_H = 11, SS = 4, BLUR_PAD = 6;
    private static final float CORNER_RADIUS = 6.0F;
    private static final float MIN_SCALE = 0.10F, MAX_SCALE = 2.00F, SCALE_STEP = 0.01F;

    private static final String[] COLOR_NAMES = {
            "Белый", "Мята", "Небо", "Золото", "Розовый", "Фиолетовый",
            "Лайм", "Оранжевый", "Алый", "Бирюза", "Индиго", "Лёд"
    };
    private static final int[] COLOR_RGB = {
            0xFFFFFF, 0x69F0AE, 0x40C4FF, 0xFFD54F, 0xFF80AB, 0xB388FF,
            0xB2FF59, 0xFFAB40, 0xFF5252, 0x18FFFF, 0x7C4DFF, 0xB3E5FC
    };
    private static final int MENU_ITEM_H = 11, MENU_WIDTH = 100, SLIDER_BLOCK_H = 19;
    private static final int MENU_HEIGHT = COLOR_NAMES.length * MENU_ITEM_H + SLIDER_BLOCK_H * 2 + 8;

    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("nearhud.properties");
    private static final KeyBinding.Category NEAR_CATEGORY = new KeyBinding.Category(Identifier.of("nearhud", "main"));
    private static final Identifier CARD_TEX_ID = Identifier.of("nearhud", "card_bg");
    private static final Identifier ARROW_TEX_ID = Identifier.of("nearhud", "smooth_arrow");

    private static final Font UI_FONT = new Font("SansSerif", Font.BOLD, 30);
    private static final Font TITLE_FONT = new Font("SansSerif", Font.BOLD, 33);
    private static final Map<String, CachedText> TEXT_CACHE = new HashMap<>();
    private static int textSeq = 0;

    private static KeyBinding toggleNearKey;
    private static boolean nearEnabled = true;
    private static float boxX = 6.0F, boxY = 52.0F, scale = 1.00F;
    private static int colorIndex = 1, maxPlayers = 50, maxDistance = 100;
    private static int lastBaseWidth = 150, lastBaseHeight = 34;
    private static float smoothCardH = -1.0F;
    private static boolean dragging = false;
    private static double dragOffsetX = 0.0, dragOffsetY = 0.0;
    private static boolean colorMenuOpen = false;
    private static int activeSlider = 0;
    private static float menuX = 0.0F, menuY = 0.0F;

    private static NativeImageBackedTexture cardTexture, arrowTexture;
    private static int texW = -1, texH = -1;
    private static int[] blurSnap = new int[0];
    private static int snapW = 0, snapH = 0;
    private static long lastBlurMs = 0L;
    private static final Map<UUID, Float> smoothAngles = new HashMap<>();
    private static final Map<UUID, Float> smoothRowY = new HashMap<>();
    private static long lastFrameNanos = System.nanoTime();
    private record CachedText(Identifier id, int w, int h) {}
    private record Entry(String name, String right, float angleDeg, float rowY) {}

    @Override
    public void onInitializeClient() {
        loadConfig();
        toggleNearKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.nearhud.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, NEAR_CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleNearKey.wasPressed()) {
                nearEnabled = !nearEnabled;
                dragging = false;
                colorMenuOpen = false;
                activeSlider = 0;
                saveConfig();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal(nearEnabled ? "Near: ВКЛ" : "Near: ВЫКЛ"), true);
                }
            }
        });

        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof ChatScreen)) {
                dragging = false;
                colorMenuOpen = false;
                activeSlider = 0;
                return;
            }
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
                if (!nearEnabled) return true;
                if (colorMenuOpen) {
                    if (click.button() == 0) {
                        int slider = getSliderAt(click.x(), click.y());
                        if (slider != 0) { activeSlider = slider; updateSlider(slider, click.x()); return false; }
                        int picked = getMenuIndexAt(click.x(), click.y());
                        if (picked >= 0) { colorIndex = picked; saveConfig(); return false; }
                    }
                    if (!isInMenu(click.x(), click.y())) colorMenuOpen = false;
                }
                if (isHovered(click.x(), click.y())) {
                    if (click.button() == 1) {
                        colorMenuOpen = !colorMenuOpen;
                        menuX = clamp((float) click.x(), 2.0F, Math.max(2.0F, scaledWidth - MENU_WIDTH - 2.0F));
                        menuY = clamp((float) click.y(), 2.0F, Math.max(2.0F, scaledHeight - MENU_HEIGHT - 2.0F));
                        return false;
                    }
                    if (click.button() == 0) {
                        dragging = true;
                        dragOffsetX = click.x() - boxX;
                        dragOffsetY = click.y() - boxY;
                        return false;
                    }
                }
                return true;
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s, click, dx, dy) -> {
                if (activeSlider != 0 && click.button() == 0) { updateSlider(activeSlider, click.x()); return false; }
                if (nearEnabled && dragging && click.button() == 0) {
                    boxX = clamp((float) (click.x() - dragOffsetX), 0.0F, Math.max(0.0F, scaledWidth - lastBaseWidth * scale));
                    boxY = clamp((float) (click.y() - dragOffsetY), 0.0F, Math.max(0.0F, scaledHeight - lastBaseHeight * scale));
                    return false;
                }
                return true;
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s, click) -> {
                if (click.button() == 0 && (dragging || activeSlider != 0)) {
                    dragging = false;
                    activeSlider = 0;
                    saveConfig();
                    return false;
                }
                return true;
            });
            ScreenMouseEvents.allowMouseScroll(screen).register((s, mx, my, hAmt, vAmt) -> {
                if (nearEnabled && isHovered(mx, my) && vAmt != 0.0) {
                    float dir = vAmt > 0.0 ? 1.0F : -1.0F;
                    scale = Math.round(clamp(scale + dir * SCALE_STEP, MIN_SCALE, MAX_SCALE) * 100.0F) / 100.0F;
                    boxX = clamp(boxX, 0.0F, Math.max(0.0F, scaledWidth - lastBaseWidth * scale));
                    boxY = clamp(boxY, 0.0F, Math.max(0.0F, scaledHeight - lastBaseHeight * scale));
                    saveConfig();
                    return false;
                }
                return true;
            });
        });
        registerHud();
    }
    private static void registerHud() {
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!nearEnabled || client.player == null || client.world == null || client.options.hudHidden) return;
            long now = System.nanoTime();
            float dt = clamp((now - lastFrameNanos) / 1_000_000_000.0F, 0.001F, 0.1F);
            lastFrameNanos = now;

            List<PlayerEntity> nearby = findNearbyPlayers(client);
            Set<UUID> aliveIds = new HashSet<>();
            float lerpFactor = clamp(dt * 14.0F, 0.0F, 1.0F);
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < nearby.size(); i++) {
                PlayerEntity p = nearby.get(i);
                UUID id = p.getUuid();
                aliveIds.add(id);
                double targetYaw = Math.toDegrees(Math.atan2(p.getZ() - client.player.getZ(), p.getX() - client.player.getX())) - 90.0;
                float goal = (float) wrapDegrees(targetYaw - client.player.getYaw());
                float prevAngle = smoothAngles.getOrDefault(id, goal);
                float nextAngle = prevAngle + (float) wrapDegrees(goal - prevAngle) * clamp(dt * 16.0F, 0.0F, 1.0F);
                smoothAngles.put(id, nextAngle);
                float targetY = HEADER_H + PAD_Y + i * ROW_H;
                float prevY = smoothRowY.getOrDefault(id, targetY);
                float nextY = prevY + (targetY - prevY) * lerpFactor;
                smoothRowY.put(id, nextY);
                int dy = (int) Math.round(p.getY() - client.player.getY());
                String h = dy >= 3 ? "выше +" + dy : (dy <= -3 ? "ниже " + dy : "на уровне");
                entries.add(new Entry(p.getName().getString(), Math.round(client.player.distanceTo(p)) + "м (" + h + ")", nextAngle, nextY));
            }
            smoothAngles.keySet().retainAll(aliveIds);
            smoothRowY.keySet().retainAll(aliveIds);
            boolean inChat = client.currentScreen instanceof ChatScreen;
            if (entries.isEmpty()) {
                if (!inChat) { smoothCardH = -1.0F; return; }
                entries.add(new Entry("Игрок", "0м (на уровне)", 0.0F, HEADER_H + PAD_Y));
            }
            renderEntries(drawContext, client, entries, inChat, lerpFactor);
        });
    }

    private static void renderEntries(DrawContext ctx, MinecraftClient client, List<Entry> entries, boolean inChat, float lerpFactor) {
        CachedText titleTex = getSmoothText(client, "Near", true);
        int maxW = titleTex.w();
        for (Entry e : entries) {
            CachedText nt = getSmoothText(client, e.name(), false);
            CachedText rt = getSmoothText(client, e.right(), false);
            maxW = Math.max(maxW, nt.w() + 16 + rt.w());
        }
        int targetH = HEADER_H + entries.size() * ROW_H + PAD_Y * 2 - 2;
        smoothCardH = smoothCardH < 0.0F ? targetH : smoothCardH + (targetH - smoothCardH) * lerpFactor;
        lastBaseWidth = maxW + PAD_X * 2;
        lastBaseHeight = Math.max(HEADER_H + ROW_H + PAD_Y * 2 - 2, Math.round(smoothCardH));
        int accent = COLOR_RGB[colorIndex], argb = 0xFF000000 | accent;
        ensureTextures(client, lastBaseWidth, lastBaseHeight, accent);

        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(boxX, boxY);
        m.scale(scale, scale);
        int cw = lastBaseWidth + BLUR_PAD * 2, ch = lastBaseHeight + BLUR_PAD * 2;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, CARD_TEX_ID, -BLUR_PAD, -BLUR_PAD, 0.0F, 0.0F, cw, ch, cw, ch);
        drawSmoothText(ctx, titleTex, (lastBaseWidth - titleTex.w()) / 2, 2, 0xFFFFFFFF);
        ctx.fill(PAD_X - 2, HEADER_H + 2, lastBaseWidth - PAD_X + 2, HEADER_H + 3, 0x48000000 | accent);
        for (Entry e : entries) {
            CachedText nt = getSmoothText(client, e.name(), false);
            CachedText rt = getSmoothText(client, e.right(), false);
            int ax = PAD_X + nt.w() + 8;
            m.pushMatrix();
            m.translate(0.0F, e.rowY());
            drawSmoothText(ctx, nt, PAD_X, 0, argb);
            m.pushMatrix();
            m.translate(ax, 5.0F);
            m.rotate((float) Math.toRadians(e.angleDeg()));
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ARROW_TEX_ID, -5, -5, 0.0F, 0.0F, 10, 10, 10, 10, argb);
            m.popMatrix();
            drawSmoothText(ctx, rt, ax + 8, 0, argb);
            m.popMatrix();
        }
        m.popMatrix();
        if (inChat && colorMenuOpen) drawMenu(ctx, client, argb);
    }

    private static CachedText getSmoothText(MinecraftClient client, String text, boolean title) {
        String key = (title ? "T:" : "B:") + text;
        CachedText hit = TEXT_CACHE.get(key);
        if (hit != null) return hit;
        if (TEXT_CACHE.size() > 160) TEXT_CACHE.clear();
        Font font = title ? TITLE_FONT : UI_FONT;
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g0 = probe.createGraphics();
        g0.setFont(font);
        FontMetrics fm = g0.getFontMetrics();
        int pw = Math.max(4, fm.stringWidth(text) + 12), ph = Math.max(12, fm.getHeight() + 8);
        g0.dispose();
        BufferedImage bi = new BufferedImage(pw, ph, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = bi.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setFont(font);
        g.setColor(new Color(0, 0, 0, 130));
        g.drawString(text, 6, fm.getAscent() + 4);
        g.setColor(Color.WHITE);
        g.drawString(text, 4, fm.getAscent() + 2);
        g.dispose();
        NativeImage ni = new NativeImage(pw, ph, true);
        for (int y = 0; y < ph; y++) for (int x = 0; x < pw; x++) ni.setColorArgb(x, y, bi.getRGB(x, y));
        Identifier id = Identifier.of("nearhud", "txt_" + (textSeq++));
        client.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "nearhud_txt", ni));
        CachedText ct = new CachedText(id, Math.max(1, Math.round(pw / (float) SS)), Math.max(1, Math.round(ph / (float) SS)));
        TEXT_CACHE.put(key, ct);
        return ct;
    }

    private static void drawSmoothText(DrawContext ctx, CachedText ct, int x, int y, int argb) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ct.id(), x, y, 0.0F, 0.0F, ct.w(), ct.h(), ct.w(), ct.h(), argb);
    }
    private static void drawMenu(DrawContext ctx, MinecraftClient client, int accentArgb) {
        int mx = Math.round(menuX), my = Math.round(menuY);
        ctx.fill(mx, my, mx + MENU_WIDTH, my + MENU_HEIGHT, 0xC8101216);
        for (int i = 0; i < COLOR_NAMES.length; i++) {
            int iy = my + 2 + i * MENU_ITEM_H;
            if (i == colorIndex) ctx.fill(mx + 2, iy, mx + MENU_WIDTH - 2, iy + MENU_ITEM_H, 0x33FFFFFF);
            ctx.fill(mx + 5, iy + 3, mx + 11, iy + 9, 0xFF000000 | COLOR_RGB[i]);
            drawSmoothText(ctx, getSmoothText(client, COLOR_NAMES[i], false), mx + 15, iy + 1, 0xFFFFFFFF);
        }
        int sy1 = my + 4 + COLOR_NAMES.length * MENU_ITEM_H;
        drawSlider(ctx, client, mx + 5, sy1, MENU_WIDTH - 10, "Игроки: " + maxPlayers, (maxPlayers - MIN_PLAYERS) / (float) (MAX_PLAYERS_LIMIT - MIN_PLAYERS), accentArgb);
        drawSlider(ctx, client, mx + 5, sy1 + SLIDER_BLOCK_H, MENU_WIDTH - 10, "Блоки: " + maxDistance, (maxDistance - MIN_DISTANCE) / (float) (MAX_DISTANCE_LIMIT - MIN_DISTANCE), accentArgb);
    }

    private static void drawSlider(DrawContext ctx, MinecraftClient client, int x, int y, int w, String label, float frac, int accentArgb) {
        drawSmoothText(ctx, getSmoothText(client, label, false), x, y - 1, 0xFFFFFFFF);
        int barY = y + 11, fillW = Math.round(w * clamp(frac, 0.0F, 1.0F));
        ctx.fill(x, barY, x + w, barY + 4, 0x992B2F38);
        ctx.fill(x, barY, x + fillW, barY + 4, accentArgb);
        int knobX = Math.max(x, Math.min(x + w - 3, x + fillW - 1));
        ctx.fill(knobX, barY - 1, knobX + 3, barY + 5, 0xFFFFFFFF);
    }

    private static void captureBlurredRegion(MinecraftClient client, int w, int h) {
        long now = System.currentTimeMillis();
        if (now - lastBlurMs < 50L && blurSnap.length == w * h && snapW == w && snapH == h) return;
        lastBlurMs = now;
        var win = client.getWindow();
        int fbW = win.getFramebufferWidth(), fbH = win.getFramebufferHeight();
        double sx = fbW / (double) Math.max(1, win.getScaledWidth());
        double sy = fbH / (double) Math.max(1, win.getScaledHeight());
        int rw = Math.max(1, Math.min(fbW, (int) Math.round(w * scale * sx)));
        int rh = Math.max(1, Math.min(fbH, (int) Math.round(h * scale * sy)));
        int rx = Math.max(0, Math.min(fbW - rw, (int) Math.round(boxX * sx)));
        int ryGl = Math.max(0, fbH - Math.max(0, Math.min(fbH - rh, (int) Math.round(boxY * sy))) - rh);
        ByteBuffer buf = BufferUtils.createByteBuffer(rw * rh * 4);
        GL11.glReadPixels(rx, ryGl, rw, rh, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        int[] down = new int[w * h];
        for (int y = 0; y < h; y++) {
            int srcY = Math.min(rh - 1, (rh - 1) - (y * rh) / h);
            for (int x = 0; x < w; x++) {
                int idx = (srcY * rw + Math.min(rw - 1, (x * rw) / w)) * 4;
                down[y * w + x] = ((buf.get(idx) & 0xFF) << 16) | ((buf.get(idx + 1) & 0xFF) << 8) | (buf.get(idx + 2) & 0xFF);
            }
        }
        int[] tmp = new int[w * h];
        int rad = 3;
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int sr = 0, sg = 0, sb = 0, cnt = 0;
                for (int k = -rad; k <= rad; k++) { int c = down[y * w + Math.max(0, Math.min(w - 1, x + k))]; sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF; cnt++; }
                tmp[y * w + x] = ((sr / cnt) << 16) | ((sg / cnt) << 8) | (sb / cnt);
            }
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int sr = 0, sg = 0, sb = 0, cnt = 0;
                for (int k = -rad; k <= rad; k++) { int c = tmp[Math.max(0, Math.min(h - 1, y + k)) * w + x]; sr += (c >> 16) & 0xFF; sg += (c >> 8) & 0xFF; sb += c & 0xFF; cnt++; }
                down[y * w + x] = ((sr / cnt) << 16) | ((sg / cnt) << 8) | (sb / cnt);
            }
        }
        blurSnap = down;
        snapW = w;
        snapH = h;
    }
    private static void ensureTextures(MinecraftClient client, int w, int h, int accentRgb) {
        if (arrowTexture == null) {
            int s = 32;
            NativeImage aImg = new NativeImage(s, s, true);
            for (int y = 0; y < s; y++) for (int x = 0; x < s; x++) {
                float px = (x + 0.5F) / s * 2.0F - 1.0F, py = (y + 0.5F) / s * 2.0F - 1.0F;
                boolean inside = py >= -0.78F && py <= 0.68F && Math.abs(px) <= (py + 0.78F) * 0.58F && !(py > 0.28F && Math.abs(px) < (py - 0.28F) * 0.9F);
                aImg.setColorArgb(x, y, inside ? 0xFFFFFFFF : 0x00000000);
            }
            arrowTexture = new NativeImageBackedTexture(() -> "nearhud_arrow", aImg);
            client.getTextureManager().registerTexture(ARROW_TEX_ID, arrowTexture);
        }
        int cw = w + BLUR_PAD * 2, ch = h + BLUR_PAD * 2, iw = cw * SS, ih = ch * SS;
        if (cardTexture == null || texW != iw || texH != ih) {
            if (cardTexture != null) cardTexture.close();
            cardTexture = new NativeImageBackedTexture(() -> "nearhud_card", new NativeImage(iw, ih, true));
            client.getTextureManager().registerTexture(CARD_TEX_ID, cardTexture);
            texW = iw;
            texH = ih;
        }
        captureBlurredRegion(client, w, h);
        NativeImage img = cardTexture.getImage();
        float phase = (System.currentTimeMillis() % 2400L) / 2400.0F, bx = w * 0.5F - 0.5F, by = h * 0.5F - 0.5F, perim = Math.max(1.0F, 2.0F * (w + h));
        int r0 = (accentRgb >> 16) & 0xFF, g0 = (accentRgb >> 8) & 0xFF, b0 = accentRgb & 0xFF;
        for (int y = 0; y < ih; y++) {
            float fy = (y + 0.5F) / SS - BLUR_PAD;
            int byIdx = Math.max(0, Math.min(h - 1, (int) fy));
            for (int x = 0; x < iw; x++) {
                float fx = (x + 0.5F) / SS - BLUR_PAD;
                float qx = Math.abs(fx - w * 0.5F) - bx + CORNER_RADIUS, qy = Math.abs(fy - h * 0.5F) - by + CORNER_RADIUS;
                float d = (float) Math.hypot(Math.max(qx, 0.0F), Math.max(qy, 0.0F)) + Math.min(Math.max(qx, qy), 0.0F) - CORNER_RADIUS;
                float outer = clamp(0.5F - d * SS * 0.5F, 0.0F, 1.0F);
                if (outer <= 0.005F) {
                    float halo = clamp(1.0F - d / (float) BLUR_PAD, 0.0F, 1.0F);
                    int ha = Math.round(halo * halo * 0.36F * 165.0F);
                    img.setColorArgb(x, y, ha > 0 ? ((ha << 24) | (r0 / 4 << 16) | (g0 / 4 << 8) | (b0 / 4)) : 0);
                    continue;
                }
                int bgSample = (snapW == w && snapH == h) ? blurSnap[byIdx * w + Math.max(0, Math.min(w - 1, (int) fx))] : 0x090B0F;
                float frost = clamp(1.0F + d / 7.5F, 0.0F, 1.0F), bBand = clamp(1.0F - Math.abs(d + 0.45F) / 0.55F, 0.0F, 1.0F);
                float pos = (fy <= 1.2F ? fx : fx >= w - 1.2F ? w + fy : fy >= h - 1.2F ? w + h + (w - fx) : 2 * w + h + (h - fy)) / perim;
                float dist = Math.min(Math.abs(pos - phase), 1.0F - Math.abs(pos - phase)), shine = clamp(1.0F - dist / 0.14F, 0.0F, 1.0F);
                shine = shine * shine * (3.0F - 2.0F * shine);
                float t = 0.40F + 0.60F * shine;
                int br = Math.round(r0 + (255 - r0) * t), bg = Math.round(g0 + (255 - g0) * t), bb = Math.round(b0 + (255 - b0) * t);
                int glassR = Math.round(((bgSample >> 16) & 0xFF) * 0.36F + 6 + frost * 6);
                int glassG = Math.round(((bgSample >> 8) & 0xFF) * 0.36F + 7 + frost * 7);
                int glassB = Math.round((bgSample & 0xFF) * 0.36F + 11 + frost * 9);
                int fr = Math.round(glassR + (br - glassR) * bBand), fg = Math.round(glassG + (bg - glassG) * bBand), fb = Math.round(glassB + (bb - glassB) * bBand);
                int fa = Math.min(255, Math.round(outer * (196.0F + frost * 24.0F + bBand * (55.0F * shine + 35.0F))));
                img.setColorArgb(x, y, (fa << 24) | (fr << 16) | (fg << 8) | fb);
            }
        }
        cardTexture.upload();
    }

    private static List<PlayerEntity> findNearbyPlayers(MinecraftClient client) {
        List<PlayerEntity> list = new ArrayList<>();
        double maxSq = (double) maxDistance * maxDistance;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p != client.player && p.isAlive() && !p.isSpectator() && client.player.squaredDistanceTo(p) <= maxSq) list.add(p);
        }
        list.sort(Comparator.comparingDouble(client.player::squaredDistanceTo));
        return list.size() > maxPlayers ? list.subList(0, maxPlayers) : list;
    }

    private static int getSliderAt(double mx, double my) {
        float sy1 = menuY + 4 + COLOR_NAMES.length * MENU_ITEM_H;
        if (mx < menuX + 3 || mx > menuX + MENU_WIDTH - 3) return 0;
        if (my >= sy1 && my < sy1 + SLIDER_BLOCK_H) return 1;
        if (my >= sy1 + SLIDER_BLOCK_H && my <= sy1 + SLIDER_BLOCK_H * 2) return 2;
        return 0;
    }

    private static void updateSlider(int id, double mx) {
        float frac = clamp((float) ((mx - (menuX + 5.0)) / (MENU_WIDTH - 10.0)), 0.0F, 1.0F);
        if (id == 1) maxPlayers = Math.round(MIN_PLAYERS + frac * (MAX_PLAYERS_LIMIT - MIN_PLAYERS));
        else if (id == 2) maxDistance = Math.round(MIN_DISTANCE + frac * (MAX_DISTANCE_LIMIT - MIN_DISTANCE));
    }

    private static boolean isHovered(double mx, double my) { return mx >= boxX && mx <= boxX + lastBaseWidth * scale && my >= boxY && my <= boxY + lastBaseHeight * scale; }
    private static boolean isInMenu(double mx, double my) { return mx >= menuX && mx <= menuX + MENU_WIDTH && my >= menuY && my <= menuY + MENU_HEIGHT; }
    private static int getMenuIndexAt(double mx, double my) { int i = (int) ((my - menuY - 2) / MENU_ITEM_H); return isInMenu(mx, my) && i >= 0 && i < COLOR_NAMES.length ? i : -1; }
    private static float clamp(float v, float min, float max) { return Math.max(min, Math.min(max, v)); }
    private static double wrapDegrees(double a) { double w = a % 360.0; return w >= 180.0 ? w - 360.0 : (w < -180.0 ? w + 360.0 : w); }

    private static void loadConfig() {
        if (!Files.exists(CONFIG_PATH)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG_PATH)) {
            p.load(in);
            boxX = Float.parseFloat(p.getProperty("x", "6.0"));
            boxY = Float.parseFloat(p.getProperty("y", "52.0"));
            scale = clamp(Float.parseFloat(p.getProperty("scale", "1.00")), MIN_SCALE, MAX_SCALE);
            colorIndex = Math.max(0, Math.min(COLOR_RGB.length - 1, Integer.parseInt(p.getProperty("color", "1"))));
            maxPlayers = Math.max(MIN_PLAYERS, Math.min(MAX_PLAYERS_LIMIT, Integer.parseInt(p.getProperty("maxPlayers", "50"))));
            maxDistance = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE_LIMIT, Integer.parseInt(p.getProperty("maxDistance", "100"))));
            nearEnabled = Boolean.parseBoolean(p.getProperty("enabled", "true"));
        } catch (Exception ignored) {}
    }

    private static void saveConfig() {
        Properties p = new Properties();
        p.setProperty("x", String.format(Locale.ROOT, "%.1f", boxX));
        p.setProperty("y", String.format(Locale.ROOT, "%.1f", boxY));
        p.setProperty("scale", String.format(Locale.ROOT, "%.2f", scale));
        p.setProperty("color", Integer.toString(colorIndex));
        p.setProperty("maxPlayers", Integer.toString(maxPlayers));
        p.setProperty("maxDistance", Integer.toString(maxDistance));
        p.setProperty("enabled", Boolean.toString(nearEnabled));
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (OutputStream out = Files.newOutputStream(CONFIG_PATH)) { p.store(out, "Near HUD settings"); }
        } catch (Exception ignored) {}
    }
}
