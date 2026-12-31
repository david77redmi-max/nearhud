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
import org.lwjgl.glfw.GLFW;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;

public class NearHudClient implements ClientModInitializer {
    private static final int MIN_DISTANCE = 1, MAX_DISTANCE_LIMIT = 100;
    private static final int MIN_PLAYERS = 1, MAX_PLAYERS_LIMIT = 50;
    private static final int PAD_X = 8, PAD_Y = 5, HEADER_H = 12, ROW_H = 11, SS = 4;
    private static final float CORNER_RADIUS = 5.5F;
    private static final float MIN_SCALE = 0.10F, MAX_SCALE = 2.00F, SCALE_STEP = 0.01F;

    private static final String[] COLOR_NAMES = {
            "Белый", "Мята", "Небо", "Золото", "Розовый", "Фиолетовый",
            "Лайм", "Оранжевый", "Алый", "Бирюза", "Индиго", "Лёд"
    };
    private static final int[] COLOR_RGB = {
            0xFFFFFF, 0x69F0AE, 0x40C4FF, 0xFFD54F, 0xFF80AB, 0xB388FF,
            0xB2FF59, 0xFFAB40, 0xFF5252, 0x18FFFF, 0x7C4DFF, 0xB3E5FC
    };
    private static final int MENU_ITEM_H = 11, MENU_WIDTH = 98, SLIDER_BLOCK_H = 19;
    private static final int MENU_HEIGHT = COLOR_NAMES.length * MENU_ITEM_H + SLIDER_BLOCK_H * 2 + 8;

    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("nearhud.properties");
    private static final KeyBinding.Category NEAR_CATEGORY = new KeyBinding.Category(Identifier.of("nearhud", "main"));
    private static final Identifier CARD_TEX_ID = Identifier.of("nearhud", "card_bg");
    private static final Identifier ARROW_TEX_ID = Identifier.of("nearhud", "smooth_arrow");

    private static KeyBinding toggleNearKey;
    private static boolean nearEnabled = true;
    private static float boxX = 6.0F, boxY = 52.0F, scale = 1.00F;
    private static int colorIndex = 1, maxPlayers = 50, maxDistance = 100;
    private static int lastBaseWidth = 150, lastBaseHeight = 34;
    private static boolean dragging = false;
    private static double dragOffsetX = 0.0, dragOffsetY = 0.0;
    private static boolean colorMenuOpen = false;
    private static int activeSlider = 0;
    private static float menuX = 0.0F, menuY = 0.0F;

    private static NativeImageBackedTexture cardTexture, arrowTexture;
    private static int texW = -1, texH = -1;
    private static final Map<UUID, Float> smoothAngles = new HashMap<>();
    private static long lastFrameNanos = System.nanoTime();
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
                        if (slider != 0) {
                            activeSlider = slider;
                            updateSlider(slider, click.x());
                            return false;
                        }
                        int picked = getMenuIndexAt(click.x(), click.y());
                        if (picked >= 0) {
                            colorIndex = picked;
                            saveConfig();
                            return false;
                        }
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
                if (activeSlider != 0 && click.button() == 0) {
                    updateSlider(activeSlider, click.x());
                    return false;
                }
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

    private record Entry(String name, String right, float angleDeg) {}

    private static void registerHud() {
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (!nearEnabled || client.player == null || client.world == null || client.options.hudHidden) return;
            long now = System.nanoTime();
            float dt = clamp((now - lastFrameNanos) / 1_000_000_000.0F, 0.001F, 0.1F);
            lastFrameNanos = now;

            List<Entry> entries = new ArrayList<>();
            for (PlayerEntity p : findNearbyPlayers(client)) {
                double targetYaw = Math.toDegrees(Math.atan2(p.getZ() - client.player.getZ(), p.getX() - client.player.getX())) - 90.0;
                float goal = (float) wrapDegrees(targetYaw - client.player.getYaw());
                float prev = smoothAngles.getOrDefault(p.getUuid(), goal);
                float next = prev + (float) wrapDegrees(goal - prev) * clamp(dt * 16.0F, 0.0F, 1.0F);
                smoothAngles.put(p.getUuid(), next);
                int dy = (int) Math.round(p.getY() - client.player.getY());
                String h = dy >= 3 ? "выше +" + dy : (dy <= -3 ? "ниже " + dy : "на уровне");
                entries.add(new Entry(p.getName().getString(), Math.round(client.player.distanceTo(p)) + "м (" + h + ")", next));
            }
            boolean inChat = client.currentScreen instanceof ChatScreen;
            if (entries.isEmpty()) {
                if (!inChat) return;
                entries.add(new Entry("Игрок", "0м (на уровне)", 0.0F));
            }
            renderEntries(drawContext, client, entries, inChat);
        });
    }

    private static void renderEntries(DrawContext ctx, MinecraftClient client, List<Entry> entries, boolean inChat) {
        String title = "Near";
        int maxW = client.textRenderer.getWidth(title);
        for (Entry e : entries) {
            maxW = Math.max(maxW, client.textRenderer.getWidth(e.name()) + 16 + client.textRenderer.getWidth(e.right()));
        }
        lastBaseWidth = maxW + PAD_X * 2;
        lastBaseHeight = HEADER_H + entries.size() * ROW_H + PAD_Y * 2 - 2;
        int accent = COLOR_RGB[colorIndex], argb = 0xFF000000 | accent;
        ensureTextures(client, lastBaseWidth, lastBaseHeight, accent);

        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(boxX, boxY);
        m.scale(scale, scale);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, CARD_TEX_ID, 0, 0, 0.0F, 0.0F, lastBaseWidth, lastBaseHeight, lastBaseWidth, lastBaseHeight);
        int titleX = (lastBaseWidth - client.textRenderer.getWidth(title)) / 2;
        ctx.drawText(client.textRenderer, title, titleX, 4, 0xFFFFFFFF, true);
        ctx.fill(PAD_X - 2, HEADER_H + 2, lastBaseWidth - PAD_X + 2, HEADER_H + 3, 0x55000000 | accent);
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            int ry = HEADER_H + PAD_Y + i * ROW_H, ax = PAD_X + client.textRenderer.getWidth(e.name()) + 8;
            ctx.drawText(client.textRenderer, e.name(), PAD_X, ry + 1, argb, true);
            m.pushMatrix();
            m.translate(ax, ry + 5.0F);
            m.rotate((float) Math.toRadians(e.angleDeg()));
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ARROW_TEX_ID, -5, -5, 0.0F, 0.0F, 10, 10, 10, 10, argb);
            m.popMatrix();
            ctx.drawText(client.textRenderer, e.right(), ax + 8, ry + 1, argb, true);
        }
        m.popMatrix();

        if (inChat && colorMenuOpen) drawMenu(ctx, client, argb);
    }
    private static void drawMenu(DrawContext ctx, MinecraftClient client, int accentArgb) {
        int mx = Math.round(menuX), my = Math.round(menuY);
        ctx.fill(mx, my, mx + MENU_WIDTH, my + MENU_HEIGHT, 0xE6121418);
        for (int i = 0; i < COLOR_NAMES.length; i++) {
            int iy = my + 2 + i * MENU_ITEM_H;
            if (i == colorIndex) ctx.fill(mx + 2, iy, mx + MENU_WIDTH - 2, iy + MENU_ITEM_H, 0x33FFFFFF);
            ctx.fill(mx + 5, iy + 3, mx + 11, iy + 9, 0xFF000000 | COLOR_RGB[i]);
            ctx.drawText(client.textRenderer, COLOR_NAMES[i], mx + 15, iy + 2, 0xFFFFFFFF, true);
        }
        int sy1 = my + 4 + COLOR_NAMES.length * MENU_ITEM_H;
        drawSlider(ctx, client, mx + 5, sy1, MENU_WIDTH - 10, "Игроки: " + maxPlayers, (maxPlayers - MIN_PLAYERS) / (float) (MAX_PLAYERS_LIMIT - MIN_PLAYERS), accentArgb);
        drawSlider(ctx, client, mx + 5, sy1 + SLIDER_BLOCK_H, MENU_WIDTH - 10, "Блоки: " + maxDistance, (maxDistance - MIN_DISTANCE) / (float) (MAX_DISTANCE_LIMIT - MIN_DISTANCE), accentArgb);
    }

    private static void drawSlider(DrawContext ctx, MinecraftClient client, int x, int y, int w, String label, float frac, int accentArgb) {
        ctx.drawText(client.textRenderer, label, x, y, 0xFFFFFFFF, true);
        int barY = y + 11, fillW = Math.round(w * clamp(frac, 0.0F, 1.0F));
        ctx.fill(x, barY, x + w, barY + 4, 0xFF2B2F38);
        ctx.fill(x, barY, x + fillW, barY + 4, accentArgb);
        int knobX = Math.max(x, Math.min(x + w - 3, x + fillW - 1));
        ctx.fill(knobX, barY - 1, knobX + 3, barY + 5, 0xFFFFFFFF);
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
        int iw = w * SS, ih = h * SS;
        if (cardTexture == null || texW != iw || texH != ih) {
            if (cardTexture != null) cardTexture.close();
            cardTexture = new NativeImageBackedTexture(() -> "nearhud_card", new NativeImage(iw, ih, true));
            client.getTextureManager().registerTexture(CARD_TEX_ID, cardTexture);
            texW = iw;
            texH = ih;
        }
        NativeImage img = cardTexture.getImage();
        float phase = (System.currentTimeMillis() % 2400L) / 2400.0F, bx = w * 0.5F - 0.5F, by = h * 0.5F - 0.5F, perim = Math.max(1.0F, 2.0F * (w + h));
        int r0 = (accentRgb >> 16) & 0xFF, g0 = (accentRgb >> 8) & 0xFF, b0 = accentRgb & 0xFF;
        for (int y = 0; y < ih; y++) {
            float fy = (y + 0.5F) / SS;
            for (int x = 0; x < iw; x++) {
                float fx = (x + 0.5F) / SS, qx = Math.abs(fx - w * 0.5F) - bx + CORNER_RADIUS, qy = Math.abs(fy - h * 0.5F) - by + CORNER_RADIUS;
                float d = (float) Math.hypot(Math.max(qx, 0.0F), Math.max(qy, 0.0F)) + Math.min(Math.max(qx, qy), 0.0F) - CORNER_RADIUS;
                float outer = clamp(0.5F - d * SS * 0.5F, 0.0F, 1.0F);
                if (outer <= 0.005F) { img.setColorArgb(x, y, 0); continue; }
                float bBand = clamp(1.0F - Math.abs(d + 0.45F) / 0.55F, 0.0F, 1.0F);
                float pos = (fy <= 1.2F ? fx : fx >= w - 1.2F ? w + fy : fy >= h - 1.2F ? w + h + (w - fx) : 2 * w + h + (h - fy)) / perim;
                float dist = Math.min(Math.abs(pos - phase), 1.0F - Math.abs(pos - phase)), shine = clamp(1.0F - dist / 0.14F, 0.0F, 1.0F);
                shine = shine * shine * (3.0F - 2.0F * shine);
                float t = 0.35F + 0.65F * shine;
                int br = Math.round(r0 + (255 - r0) * t), bg = Math.round(g0 + (255 - g0) * t), bb = Math.round(b0 + (255 - b0) * t);
                int fr = Math.round(0x10 + (br - 0x10) * bBand), fg = Math.round(0x12 + (bg - 0x12) * bBand), fb = Math.round(0x16 + (bb - 0x16) * bBand);
                img.setColorArgb(x, y, (Math.min(255, Math.round(outer * (185.0F + bBand * (70.0F * shine + 55.0F)))) << 24) | (fr << 16) | (fg << 8) | fb);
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
