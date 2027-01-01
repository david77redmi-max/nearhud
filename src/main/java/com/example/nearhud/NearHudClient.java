package com.example.nearhud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;

public class NearHudClient implements ClientModInitializer {
    private static final int MIN_DISTANCE = 1, MAX_DISTANCE_LIMIT = 200;
    private static final int MIN_PLAYERS = 1, MAX_PLAYERS_LIMIT = 100;
    private static final int FRIEND_RGB = 0x00E676;
    private static final int PAD_X = 10, PAD_Y = 7, HEADER_H = 13, ROW_H = 11, SS = 8, GLOW_PAD = 5;
    private static final float CORNER_RADIUS = 8.5F, PANEL_RADIUS = 7.0F;
    private static final float MIN_SCALE = 0.10F, MAX_SCALE = 2.00F, SCALE_STEP = 0.01F;

    private static final String[] COLOR_NAMES = {
            "Радуга", "Белый", "Мята", "Небо", "Золото", "Розовый", "Фиолетовый", "Лайм", "Оранжевый", "Алый",
            "Бирюза", "Индиго", "Лёд", "Снег", "Жемчуг", "Серебро", "Сталь", "Графит", "Изумруд", "Нефрит",
            "Хвоя", "Олива", "Шалфей", "Фисташка", "Аква", "Лазурь", "Кобальт", "Сапфир", "Деним", "Ультрамарин",
            "Янтарь", "Мёд", "Песок", "Лимон", "Канарейка", "Персик", "Коралл", "Лосось", "Мандарин", "Рубин",
            "Вишня", "Малина", "Фуксия", "Пион", "Сакура", "Лаванда", "Сирень", "Аметист", "Слива", "Орхидея",
            "Неон-циан", "Неон-лайм", "Неон-роза", "Неон-фиолет", "Неон-алый", "Электрик", "Кислота", "Плазма", "Лазер", "Топаз",
            "Опал", "Берилл", "Хризолит", "Малахит", "Турмалин", "Гранат", "Шпинель", "Танзанит", "Морганит", "Кунцит",
            "Цитрин", "Авантюрин", "Звезда", "Комета", "Аврора", "Закат", "Рассвет", "Сумерки", "Полночь", "Гроза",
            "Иней", "Мороз", "Кристалл", "Бриз", "Лагуна", "Океан", "Прибой", "Мох", "Бамбук", "Киви",
            "Матча", "Ваниль", "Крем", "Шампань", "Карамель", "Абрикос", "Манго", "Арбуз", "Клубника", "Ежевика"
    };
    private static final int[] COLOR_RGB = {
            0xFF55AA, 0xFFFFFF, 0x69F0AE, 0x40C4FF, 0xFFD54F, 0xFF80AB, 0xB388FF, 0xB2FF59, 0xFFAB40, 0xFF5252,
            0x18FFFF, 0x7C4DFF, 0xB3E5FC, 0xF5F7FA, 0xEAECEF, 0xCFD8DC, 0x90A4AE, 0x78909C, 0x00E676, 0x26A69A,
            0x66BB6A, 0x9CCC65, 0xA5D6A7, 0xCCFF90, 0x00E5FF, 0x29B6F6, 0x2979FF, 0x448AFF, 0x5C6BC0, 0x536DFE,
            0xFFC400, 0xFFD740, 0xFFE082, 0xFFEE58, 0xFFFF00, 0xFFCC80, 0xFF8A65, 0xFF9E80, 0xFF9100, 0xFF1744,
            0xE91E63, 0xF50057, 0xFF4081, 0xF48FB1, 0xFCE4EC, 0xD1C4E9, 0xCE93D8, 0xEA80FC, 0xAA00FF, 0xE040FB,
            0x00F5FF, 0x76FF03, 0xFF2E93, 0x9D4EDD, 0xFF2A54, 0x3A86FF, 0xCCFF00, 0xC77DFF, 0xFF006E, 0x48CAE4,
            0xA8DADC, 0x52B788, 0x95D5B2, 0x2EC4B6, 0xFF6B9D, 0xE63946, 0xFF4D6D, 0x7B2CBF, 0xF7A1C4, 0xE0AAFF,
            0xFFD166, 0x74C69D, 0xFFF3B0, 0x90E0EF, 0x56CFE1, 0xFF7B54, 0xFFB26B, 0x9B72CF, 0x6C80FF, 0x7F95D1,
            0xCAF0F8, 0xADE8F4, 0xE0FBFC, 0x72EFDD, 0x48BFE3, 0x4EA8DE, 0x64DFDF, 0x8AC926, 0xA7C957, 0xB5E48C,
            0xD9ED92, 0xFFF8DC, 0xFFE5D9, 0xF7E7CE, 0xF4A261, 0xFFBE76, 0xFFA62B, 0xFF5E78, 0xFF477E, 0xB565D9
    };
    private static final int PANEL_HEADER_H = 14, VISIBLE_COLORS = 12, MENU_ITEM_H = 11, MENU_WIDTH = 98;
    private static final int MENU_HEIGHT = PANEL_HEADER_H + VISIBLE_COLORS * MENU_ITEM_H + 8;
    private static final int SIDE_WIDTH = 118, SLIDER_BLOCK_H = 20, FRIEND_ROW_H = 12;
    private static final int FRIENDS_TOP_OFFSET = PANEL_HEADER_H + 5 + SLIDER_BLOCK_H * 2 + 4;
    private static final int SIDE_HEIGHT = FRIENDS_TOP_OFFSET + PANEL_HEADER_H + FRIEND_ROW_H * 3 + 8;
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("nearhud.properties");
    private static final KeyBinding.Category NEAR_CATEGORY = new KeyBinding.Category(Identifier.of("nearhud", "main"));
    private static final Identifier CARD_TEX_ID = Identifier.of("nearhud", "card_bg");
    private static final Identifier COLOR_PANEL_ID = Identifier.of("nearhud", "color_panel");
    private static final Identifier SIDE_PANEL_ID = Identifier.of("nearhud", "side_panel");
    private static final Identifier ARROW_TEX_ID = Identifier.of("nearhud", "smooth_arrow");

    private static final Font UI_FONT = new Font("SansSerif", Font.BOLD, 30);
    private static final Font TITLE_FONT = new Font("SansSerif", Font.BOLD, 33);
    private static final Map<String, CachedText> TEXT_CACHE = new HashMap<>();
    private static int textSeq = 0;

    private static KeyBinding toggleNearKey;
    private static boolean nearEnabled = true, friendsOnly = false, bindingFriendKey = false, friendKeyWasDown = false;
    private static int friendKeyCode = GLFW.GLFW_KEY_UNKNOWN;
    private static final Set<String> FRIENDS = new LinkedHashSet<>();
    private static float boxX = 6.0F, boxY = 52.0F, scale = 1.00F;
    private static int colorIndex = 2, colorScroll = 0, maxPlayers = 100, maxDistance = 200;
    private static int lastBaseWidth = 150, lastBaseHeight = 34;
    private static float smoothCardH = -1.0F;
    private static boolean dragging = false, colorMenuOpen = false;
    private static double dragOffsetX = 0.0, dragOffsetY = 0.0;
    private static int activeSlider = 0;
    private static float menuX = 0.0F, menuY = 0.0F, sideX = 0.0F, sideY = 0.0F;

    private static NativeImageBackedTexture cardTexture, colorPanelTex, sidePanelTex, arrowTexture;
    private static int texW = -1, texH = -1;
    private static final Map<UUID, Float> smoothAngles = new HashMap<>();
    private static final Map<UUID, Float> smoothRowY = new HashMap<>();
    private static long lastFrameNanos = System.nanoTime();

    private record CachedText(Identifier id, int w, int h) {}
    private record Entry(String name, String right, float angleDeg, float rowY, boolean friend) {}

    @Override
    public void onInitializeClient() {
        loadConfig();
        colorScroll = Math.max(0, Math.min(COLOR_NAMES.length - VISIBLE_COLORS, colorIndex - VISIBLE_COLORS / 2));
        toggleNearKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.nearhud.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_V, NEAR_CATEGORY));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleNearKey.wasPressed()) {
                nearEnabled = !nearEnabled;
                dragging = false;
                colorMenuOpen = false;
                bindingFriendKey = false;
                activeSlider = 0;
                saveConfig();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal(nearEnabled ? "Near: ВКЛ" : "Near: ВЫКЛ"), true);
                }
            }
            if (friendKeyCode != GLFW.GLFW_KEY_UNKNOWN && client.currentScreen == null && client.getWindow() != null) {
                boolean down = InputUtil.isKeyPressed(client.getWindow(), friendKeyCode);
                if (down && !friendKeyWasDown) toggleLookedFriend(client);
                friendKeyWasDown = down;
            } else {
                friendKeyWasDown = false;
            }
        });
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof TitleScreen) {
                ScreenEvents.afterRender(screen).register((s, ctx, mx, my, delta) -> {
                    CachedText badge = getSmoothText(client, "Near HUD • by David", true);
                    drawSmoothText(ctx, badge, (scaledWidth - badge.w()) / 2, 8, 0xFF000000 | getAccentRgb(0.0F));
                });
                return;
            }
            if (!(screen instanceof ChatScreen)) {
                dragging = false;
                colorMenuOpen = false;
                bindingFriendKey = false;
                activeSlider = 0;
                return;
            }
            ScreenKeyboardEvents.allowKeyPress(screen).register((s, keyInput) -> {
                if (bindingFriendKey) {
                    int key = keyInput.key();
                    friendKeyCode = (key == GLFW.GLFW_KEY_ESCAPE) ? GLFW.GLFW_KEY_UNKNOWN : key;
                    bindingFriendKey = false;
                    saveConfig();
                    return false;
                }
                return true;
            });
            ScreenMouseEvents.allowMouseClick(screen).register((s, click) -> {
                if (!nearEnabled) return true;
                if (colorMenuOpen) {
                    int friendRow = getFriendRowAt(click.x(), click.y());
                    if (friendRow == 0 && click.button() == 0) { bindingFriendKey = !bindingFriendKey; return false; }
                    if (friendRow == 1 && click.button() == 1) { FRIENDS.clear(); saveConfig(); return false; }
                    if (friendRow == 2 && click.button() == 0) { friendsOnly = !friendsOnly; saveConfig(); return false; }
                    if (click.button() == 0) {
                        bindingFriendKey = false;
                        int slider = getSliderAt(click.x(), click.y());
                        if (slider != 0) { activeSlider = slider; updateSlider(slider, click.x()); return false; }
                        int picked = getMenuIndexAt(click.x(), click.y());
                        if (picked >= 0) { colorIndex = picked; saveConfig(); return false; }
                    }
                    if (!isInAnyMenu(click.x(), click.y())) { colorMenuOpen = false; bindingFriendKey = false; }
                }
                if (isHovered(click.x(), click.y())) {
                    if (click.button() == 1) {
                        colorMenuOpen = !colorMenuOpen;
                        bindingFriendKey = false;
                        menuX = clamp((float) click.x(), 2.0F, Math.max(2.0F, scaledWidth - MENU_WIDTH - 2.0F));
                        menuY = clamp((float) click.y(), 2.0F, Math.max(2.0F, scaledHeight - MENU_HEIGHT - 2.0F));
                        float rightX = menuX + MENU_WIDTH + 5.0F;
                        sideX = (rightX + SIDE_WIDTH + 2.0F <= scaledWidth) ? rightX : Math.max(2.0F, menuX - SIDE_WIDTH - 5.0F);
                        sideY = clamp(menuY, 2.0F, Math.max(2.0F, scaledHeight - SIDE_HEIGHT - 2.0F));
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
                if (!nearEnabled || vAmt == 0.0) return true;
                if (colorMenuOpen && isInColorMenu(mx, my)) {
                    int step = vAmt > 0.0 ? -1 : 1;
                    colorScroll = Math.max(0, Math.min(COLOR_NAMES.length - VISIBLE_COLORS, colorScroll + step));
                    return false;
                }
                if (isHovered(mx, my)) {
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
    private static String cleanName(String raw) {
        return raw == null ? "" : raw.replaceAll("§[0-9a-fk-orA-FK-OR]", "");
    }

    private static boolean isFriend(String name) {
        return FRIENDS.contains(cleanName(name).toLowerCase(Locale.ROOT));
    }

    private static void toggleLookedFriend(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        PlayerEntity target = (client.targetedEntity instanceof PlayerEntity tp && tp != client.player) ? tp : null;
        if (target == null) {
            Vec3d eye = client.player.getEyePos(), look = client.player.getRotationVec(1.0F).normalize();
            double bestDot = 0.92;
            for (PlayerEntity p : client.world.getPlayers()) {
                if (p == client.player || !p.isAlive() || p.isSpectator() || client.player.distanceTo(p) > MAX_DISTANCE_LIMIT) continue;
                Vec3d dir = p.getEyePos().subtract(eye).normalize();
                double dot = look.dotProduct(dir);
                if (dot > bestDot) { bestDot = dot; target = p; }
            }
        }
        if (target == null) {
            client.player.sendMessage(Text.literal("Наведись на игрока"), true);
            return;
        }
        String name = cleanName(target.getName().getString());
        String key = name.toLowerCase(Locale.ROOT);
        boolean added = FRIENDS.add(key);
        if (!added) FRIENDS.remove(key);
        saveConfig();
        client.player.sendMessage(Text.literal(added ? "Друг + " + name : "Друг - " + name), true);
    }

    private static int getRainbowRgb(float yNorm) {
        float flow = (System.currentTimeMillis() % 4200L) / 4200.0F;
        float hue = (yNorm * 0.65F - flow) % 1.0F;
        if (hue < 0.0F) hue += 1.0F;
        return Color.HSBtoRGB(hue, 0.78F, 1.0F) & 0xFFFFFF;
    }

    private static int getAccentRgb(float yNorm) {
        return colorIndex == 0 ? getRainbowRgb(yNorm) : COLOR_RGB[colorIndex];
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
                String name = cleanName(p.getName().getString());
                boolean friend = isFriend(name);
                int dy = (int) Math.round(p.getY() - client.player.getY());
                String dist = Math.round(client.player.distanceTo(p)) + "м";
                String right = dy >= 3 ? dist + " (верх)" : (dy <= -3 ? dist + " (вниз)" : dist);
                entries.add(new Entry(friend ? "★ " + name : name, right, nextAngle, nextY, friend));
            }
            smoothAngles.keySet().retainAll(aliveIds);
            smoothRowY.keySet().retainAll(aliveIds);
            boolean inChat = client.currentScreen instanceof ChatScreen;
            if (entries.isEmpty()) {
                if (!inChat) { smoothCardH = -1.0F; return; }
                entries.add(new Entry("Игрок", "0м", 0.0F, HEADER_H + PAD_Y, false));
            }
            renderEntries(drawContext, client, entries, inChat, lerpFactor);
        });
    }
    private static void renderEntries(DrawContext ctx, MinecraftClient client, List<Entry> entries, boolean inChat, float lerpFactor) {
        CachedText titleTex = getSmoothText(client, "Near", true);
        int maxW = titleTex.w();
        for (Entry e : entries) {
            maxW = Math.max(maxW, getSmoothText(client, e.name(), false).w() + 16 + getSmoothText(client, e.right(), false).w());
        }
        int targetH = HEADER_H + entries.size() * ROW_H + PAD_Y * 2 - 2;
        smoothCardH = smoothCardH < 0.0F ? targetH : smoothCardH + (targetH - smoothCardH) * lerpFactor;
        lastBaseWidth = maxW + PAD_X * 2;
        lastBaseHeight = Math.max(HEADER_H + ROW_H + PAD_Y * 2 - 2, Math.round(smoothCardH));
        ensureTextures(client, lastBaseWidth, lastBaseHeight);

        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(boxX, boxY);
        m.scale(scale, scale);
        int cw = lastBaseWidth + GLOW_PAD * 2, ch = lastBaseHeight + GLOW_PAD * 2;
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, CARD_TEX_ID, -GLOW_PAD, -GLOW_PAD, 0.0F, 0.0F, cw, ch, cw, ch);
        drawSmoothText(ctx, titleTex, (lastBaseWidth - titleTex.w()) / 2, 2, 0xFFFFFFFF);
        ctx.fill(PAD_X - 2, HEADER_H + 2, lastBaseWidth - PAD_X + 2, HEADER_H + 3, 0x66000000 | getAccentRgb(0.15F));
        for (Entry e : entries) {
            int rowArgb = 0xFF000000 | (e.friend() ? FRIEND_RGB : getAccentRgb(clamp(e.rowY() / Math.max(1.0F, lastBaseHeight), 0.0F, 1.0F)));
            CachedText nt = getSmoothText(client, e.name(), false);
            CachedText rt = getSmoothText(client, e.right(), false);
            int ax = PAD_X + nt.w() + 8;
            m.pushMatrix();
            m.translate(0.0F, e.rowY());
            drawSmoothText(ctx, nt, PAD_X, 0, rowArgb);
            m.pushMatrix();
            m.translate(ax, 5.0F);
            m.rotate((float) Math.toRadians(e.angleDeg()));
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ARROW_TEX_ID, -5, -5, 0.0F, 0.0F, 10, 10, 10, 10, rowArgb);
            m.popMatrix();
            drawSmoothText(ctx, rt, ax + 8, 0, rowArgb);
            m.popMatrix();
        }
        m.popMatrix();
        if (inChat && colorMenuOpen) drawMenu(ctx, client);
    }

    private static CachedText getSmoothText(MinecraftClient client, String text, boolean title) {
        String key = (title ? "T:" : "B:") + text;
        CachedText hit = TEXT_CACHE.get(key);
        if (hit != null) return hit;
        if (TEXT_CACHE.size() > 280) TEXT_CACHE.clear();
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
        g.setColor(new Color(0, 0, 0, 145));
        g.drawString(text, 6, fm.getAscent() + 4);
        g.setColor(Color.WHITE);
        g.drawString(text, 4, fm.getAscent() + 2);
        g.dispose();
        NativeImage ni = new NativeImage(pw, ph, true);
        for (int y = 0; y < ph; y++) for (int x = 0; x < pw; x++) ni.setColorArgb(x, y, bi.getRGB(x, y));
        Identifier id = Identifier.of("nearhud", "txt_" + (textSeq++));
        client.getTextureManager().registerTexture(id, new NativeImageBackedTexture(() -> "nearhud_txt", ni));
        CachedText ct = new CachedText(id, Math.max(1, Math.round(pw / 4.0F)), Math.max(1, Math.round(ph / 4.0F)));
        TEXT_CACHE.put(key, ct);
        return ct;
    }

    private static void drawSmoothText(DrawContext ctx, CachedText ct, int x, int y, int argb) {
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, ct.id(), x, y, 0.0F, 0.0F, ct.w(), ct.h(), ct.w(), ct.h(), argb);
    }

    private static String getFriendKeyLabel() {
        if (bindingFriendKey) return "Нажми клавишу...";
        if (friendKeyCode == GLFW.GLFW_KEY_UNKNOWN) return "Нет";
        return InputUtil.Type.KEYSYM.createFromCode(friendKeyCode).getLocalizedText().getString();
    }

    private static void drawMenu(DrawContext ctx, MinecraftClient client) {
        int mx = Math.round(menuX), my = Math.round(menuY);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, COLOR_PANEL_ID, mx, my, 0.0F, 0.0F, MENU_WIDTH, MENU_HEIGHT, MENU_WIDTH, MENU_HEIGHT);
        CachedText cTitle = getSmoothText(client, "Colors", true);
        drawSmoothText(ctx, cTitle, mx + (MENU_WIDTH - cTitle.w()) / 2, my + 2, 0xFFFFFFFF);
        ctx.fill(mx + 6, my + PANEL_HEADER_H, mx + MENU_WIDTH - 6, my + PANEL_HEADER_H + 1, 0x66000000 | getAccentRgb(0.15F));
        int listTop = my + PANEL_HEADER_H + 3;
        for (int row = 0; row < VISIBLE_COLORS; row++) {
            int idx = colorScroll + row;
            if (idx >= COLOR_NAMES.length) break;
            int iy = listTop + row * MENU_ITEM_H;
            if (idx == colorIndex) ctx.fill(mx + 4, iy, mx + MENU_WIDTH - 8, iy + MENU_ITEM_H, 0x3AFFFFFF);
            int swatch = idx == 0 ? getRainbowRgb(row / (float) VISIBLE_COLORS) : COLOR_RGB[idx];
            ctx.fill(mx + 6, iy + 3, mx + 12, iy + 9, 0xFF000000 | swatch);
            drawSmoothText(ctx, getSmoothText(client, COLOR_NAMES[idx], false), mx + 16, iy + 1, 0xFFFFFFFF);
        }
        int trackH = VISIBLE_COLORS * MENU_ITEM_H, thumbH = Math.max(14, (trackH * VISIBLE_COLORS) / COLOR_NAMES.length);
        int maxScroll = Math.max(1, COLOR_NAMES.length - VISIBLE_COLORS);
        int thumbY = listTop + ((trackH - thumbH) * colorScroll) / maxScroll;
        ctx.fill(mx + MENU_WIDTH - 5, listTop, mx + MENU_WIDTH - 3, listTop + trackH, 0x44FFFFFF);
        ctx.fill(mx + MENU_WIDTH - 5, thumbY, mx + MENU_WIDTH - 3, thumbY + thumbH, 0xFF000000 | getAccentRgb(0.5F));

        int sx = Math.round(sideX), sy = Math.round(sideY);
        ctx.drawTexture(RenderPipelines.GUI_TEXTURED, SIDE_PANEL_ID, sx, sy, 0.0F, 0.0F, SIDE_WIDTH, SIDE_HEIGHT, SIDE_WIDTH, SIDE_HEIGHT);
        CachedText sTitle = getSmoothText(client, "Range", true);
        drawSmoothText(ctx, sTitle, sx + (SIDE_WIDTH - sTitle.w()) / 2, sy + 2, 0xFFFFFFFF);
        ctx.fill(sx + 6, sy + PANEL_HEADER_H, sx + SIDE_WIDTH - 6, sy + PANEL_HEADER_H + 1, 0x66000000 | getAccentRgb(0.15F));
        drawSlider(ctx, client, sx + 7, sy + PANEL_HEADER_H + 5, SIDE_WIDTH - 14, "Игроки: " + maxPlayers, (maxPlayers - MIN_PLAYERS) / (float) (MAX_PLAYERS_LIMIT - MIN_PLAYERS), 0xFF000000 | getAccentRgb(0.35F));
        drawSlider(ctx, client, sx + 7, sy + PANEL_HEADER_H + 5 + SLIDER_BLOCK_H, SIDE_WIDTH - 14, "Блоки: " + maxDistance, (maxDistance - MIN_DISTANCE) / (float) (MAX_DISTANCE_LIMIT - MIN_DISTANCE), 0xFF000000 | getAccentRgb(0.75F));

        int fy = sy + FRIENDS_TOP_OFFSET;
        CachedText fTitle = getSmoothText(client, "Friends", true);
        drawSmoothText(ctx, fTitle, sx + (SIDE_WIDTH - fTitle.w()) / 2, fy + 1, 0xFF000000 | FRIEND_RGB);
        ctx.fill(sx + 6, fy + PANEL_HEADER_H - 1, sx + SIDE_WIDTH - 6, fy + PANEL_HEADER_H, 0x77000000 | FRIEND_RGB);
        int fRows = fy + PANEL_HEADER_H + 2;
        drawSmoothText(ctx, getSmoothText(client, "Добавить друга: (" + getFriendKeyLabel() + ")", false), sx + 6, fRows, bindingFriendKey ? (0xFF000000 | FRIEND_RGB) : 0xFFFFFFFF);
        drawSmoothText(ctx, getSmoothText(client, "Друзей: " + FRIENDS.size() + " (ПКМ сброс)", false), sx + 6, fRows + FRIEND_ROW_H, 0xFFCCCCCC);
        drawSmoothText(ctx, getSmoothText(client, "Только друзья: " + (friendsOnly ? "ВКЛ" : "ВЫКЛ"), false), sx + 6, fRows + FRIEND_ROW_H * 2, friendsOnly ? (0xFF000000 | FRIEND_RGB) : 0xFFFFFFFF);
    }

    private static void drawSlider(DrawContext ctx, MinecraftClient client, int x, int y, int w, String label, float frac, int accentArgb) {
        drawSmoothText(ctx, getSmoothText(client, label, false), x, y - 1, 0xFFFFFFFF);
        int barY = y + 11, fillW = Math.round(w * clamp(frac, 0.0F, 1.0F));
        ctx.fill(x, barY, x + w, barY + 4, 0xAA252A34);
        ctx.fill(x, barY, x + fillW, barY + 4, accentArgb);
        int knobX = Math.max(x, Math.min(x + w - 3, x + fillW - 1));
        ctx.fill(knobX, barY - 1, knobX + 3, barY + 5, 0xFFFFFFFF);
    }
    private static NativeImageBackedTexture updateRoundedPanel(MinecraftClient client, Identifier id, NativeImageBackedTexture tex, int w, int h, float rad, String label) {
        int ss = 4, iw = w * ss, ih = h * ss;
        if (tex == null || tex.getImage() == null || tex.getImage().getWidth() != iw || tex.getImage().getHeight() != ih) {
            if (tex != null) tex.close();
            tex = new NativeImageBackedTexture(() -> label, new NativeImage(iw, ih, true));
            client.getTextureManager().registerTexture(id, tex);
        }
        NativeImage img = tex.getImage();
        float bx = w * 0.5F - 0.5F, by = h * 0.5F - 0.5F;
        for (int y = 0; y < ih; y++) {
            float fy = (y + 0.5F) / ss;
            int rgb = getAccentRgb(fy / h);
            int r0 = (rgb >> 16) & 0xFF, g0 = (rgb >> 8) & 0xFF, b0 = rgb & 0xFF;
            for (int x = 0; x < iw; x++) {
                float fx = (x + 0.5F) / ss;
                float qx = Math.abs(fx - w * 0.5F) - bx + rad, qy = Math.abs(fy - h * 0.5F) - by + rad;
                float d = (float) Math.hypot(Math.max(qx, 0.0F), Math.max(qy, 0.0F)) + Math.min(Math.max(qx, qy), 0.0F) - rad;
                float outer = clamp(0.5F - d * ss * 0.5F, 0.0F, 1.0F);
                if (outer <= 0.004F) { img.setColorArgb(x, y, 0); continue; }
                float bBand = clamp(1.0F - Math.abs(d + 0.45F) / 0.55F, 0.0F, 1.0F);
                int fr = Math.round(10 + (r0 - 10) * bBand * 0.88F), fg = Math.round(12 + (g0 - 12) * bBand * 0.88F), fb = Math.round(17 + (b0 - 17) * bBand * 0.88F);
                int fa = Math.min(255, Math.round(outer * (216.0F + bBand * 39.0F)));
                img.setColorArgb(x, y, (fa << 24) | (fr << 16) | (fg << 8) | fb);
            }
        }
        tex.upload();
        return tex;
    }

    private static void ensureTextures(MinecraftClient client, int w, int h) {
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
        if (colorMenuOpen || colorPanelTex == null || sidePanelTex == null) {
            colorPanelTex = updateRoundedPanel(client, COLOR_PANEL_ID, colorPanelTex, MENU_WIDTH, MENU_HEIGHT, PANEL_RADIUS, "nearhud_colors");
            sidePanelTex = updateRoundedPanel(client, SIDE_PANEL_ID, sidePanelTex, SIDE_WIDTH, SIDE_HEIGHT, PANEL_RADIUS, "nearhud_side");
        }
        int cw = w + GLOW_PAD * 2, ch = h + GLOW_PAD * 2;
        int effSs = (cw * ch > 85000) ? 4 : SS;
        int iw = cw * effSs, ih = ch * effSs;
        if (cardTexture == null || texW != iw || texH != ih) {
            if (cardTexture != null) cardTexture.close();
            cardTexture = new NativeImageBackedTexture(() -> "nearhud_card", new NativeImage(iw, ih, true));
            client.getTextureManager().registerTexture(CARD_TEX_ID, cardTexture);
            texW = iw;
            texH = ih;
        }
        NativeImage img = cardTexture.getImage();
        float phase = (System.currentTimeMillis() % 2000L) / 2000.0F, bx = w * 0.5F - 0.5F, by = h * 0.5F - 0.5F, perim = Math.max(1.0F, 2.0F * (w + h));
        float rad = Math.min(CORNER_RADIUS, Math.min(w, h) * 0.48F);
        for (int y = 0; y < ih; y++) {
            float fy = (y + 0.5F) / effSs - GLOW_PAD;
            int rgb = getAccentRgb(clamp(fy / Math.max(1.0F, h), 0.0F, 1.0F));
            int r0 = (rgb >> 16) & 0xFF, g0 = (rgb >> 8) & 0xFF, b0 = rgb & 0xFF;
            for (int x = 0; x < iw; x++) {
                float fx = (x + 0.5F) / effSs - GLOW_PAD;
                float qx = Math.abs(fx - w * 0.5F) - bx + rad, qy = Math.abs(fy - h * 0.5F) - by + rad;
                float d = (float) Math.hypot(Math.max(qx, 0.0F), Math.max(qy, 0.0F)) + Math.min(Math.max(qx, qy), 0.0F) - rad;
                float outer = clamp(0.5F - d * effSs * 0.5F, 0.0F, 1.0F);
                if (outer <= 0.004F) {
                    float halo = clamp(1.0F - d / (float) GLOW_PAD, 0.0F, 1.0F);
                    int ha = Math.round(halo * halo * 0.30F * 145.0F);
                    img.setColorArgb(x, y, ha > 0 ? ((ha << 24) | (r0 / 3 << 16) | (g0 / 3 << 8) | (b0 / 3)) : 0);
                    continue;
                }
                float bBand = clamp(1.0F - Math.abs(d + 0.50F) / 0.85F, 0.0F, 1.0F);
                float pos = (fy <= 1.5F ? fx : fx >= w - 1.5F ? w + fy : fy >= h - 1.5F ? w + h + (w - fx) : 2 * w + h + (h - fy)) / perim;
                float dist = Math.min(Math.abs(pos - phase), 1.0F - Math.abs(pos - phase));
                float shine = clamp(1.0F - dist / 0.22F, 0.0F, 1.0F);
                shine = shine * shine * (3.0F - 2.0F * shine);
                float t = 0.20F + 0.80F * shine;
                int br = Math.min(255, Math.round(r0 + (255 - r0) * t)), bg = Math.min(255, Math.round(g0 + (255 - g0) * t)), bb = Math.min(255, Math.round(b0 + (255 - b0) * t));
                int fr = Math.round(9 + (br - 9) * bBand), fg = Math.round(11 + (bg - 11) * bBand), fb = Math.round(16 + (bb - 16) * bBand);
                int fa = Math.min(255, Math.round(outer * (212.0F + bBand * (43.0F * shine + 28.0F))));
                img.setColorArgb(x, y, (fa << 24) | (fr << 16) | (fg << 8) | fb);
            }
        }
        cardTexture.upload();
    }

    private static List<PlayerEntity> findNearbyPlayers(MinecraftClient client) {
        List<PlayerEntity> list = new ArrayList<>();
        double maxSq = (double) maxDistance * maxDistance;
        for (PlayerEntity p : client.world.getPlayers()) {
            if (p == client.player || !p.isAlive() || p.isSpectator() || client.player.squaredDistanceTo(p) > maxSq) continue;
            if (friendsOnly && !isFriend(p.getName().getString())) continue;
            list.add(p);
        }
        list.sort(Comparator.<PlayerEntity, Boolean>comparing(p -> !isFriend(p.getName().getString()))
                .thenComparingDouble(client.player::squaredDistanceTo));
        return list.size() > maxPlayers ? list.subList(0, maxPlayers) : list;
    }

    private static int getSliderAt(double mx, double my) {
        float top = sideY + PANEL_HEADER_H + 4;
        if (mx < sideX + 4 || mx > sideX + SIDE_WIDTH - 4) return 0;
        if (my >= top && my < top + SLIDER_BLOCK_H) return 1;
        if (my >= top + SLIDER_BLOCK_H && my < sideY + FRIENDS_TOP_OFFSET) return 2;
        return 0;
    }

    private static int getFriendRowAt(double mx, double my) {
        float top = sideY + FRIENDS_TOP_OFFSET + PANEL_HEADER_H + 1;
        if (mx < sideX + 4 || mx > sideX + SIDE_WIDTH - 4 || my < top || my > sideY + SIDE_HEIGHT - 3) return -1;
        int row = (int) ((my - top) / FRIEND_ROW_H);
        return (row >= 0 && row < 3) ? row : -1;
    }

    private static void updateSlider(int id, double mx) {
        float frac = clamp((float) ((mx - (sideX + 7.0)) / (SIDE_WIDTH - 14.0)), 0.0F, 1.0F);
        if (id == 1) maxPlayers = Math.round(MIN_PLAYERS + frac * (MAX_PLAYERS_LIMIT - MIN_PLAYERS));
        else if (id == 2) maxDistance = Math.round(MIN_DISTANCE + frac * (MAX_DISTANCE_LIMIT - MIN_DISTANCE));
    }

    private static boolean isHovered(double mx, double my) { return mx >= boxX && mx <= boxX + lastBaseWidth * scale && my >= boxY && my <= boxY + lastBaseHeight * scale; }
    private static boolean isInColorMenu(double mx, double my) { return mx >= menuX && mx <= menuX + MENU_WIDTH && my >= menuY && my <= menuY + MENU_HEIGHT; }
    private static boolean isInAnyMenu(double mx, double my) { return isInColorMenu(mx, my) || (mx >= sideX && mx <= sideX + SIDE_WIDTH && my >= sideY && my <= sideY + SIDE_HEIGHT); }
    private static int getMenuIndexAt(double mx, double my) { int row = (int) ((my - (menuY + PANEL_HEADER_H + 3)) / MENU_ITEM_H); int idx = colorScroll + row; return isInColorMenu(mx, my) && row >= 0 && row < VISIBLE_COLORS && idx < COLOR_NAMES.length ? idx : -1; }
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
            colorIndex = Math.max(0, Math.min(COLOR_RGB.length - 1, Integer.parseInt(p.getProperty("color", "2"))));
            maxPlayers = Math.max(MIN_PLAYERS, Math.min(MAX_PLAYERS_LIMIT, Integer.parseInt(p.getProperty("maxPlayers", "100"))));
            maxDistance = Math.max(MIN_DISTANCE, Math.min(MAX_DISTANCE_LIMIT, Integer.parseInt(p.getProperty("maxDistance", "200"))));
            nearEnabled = Boolean.parseBoolean(p.getProperty("enabled", "true"));
            friendsOnly = Boolean.parseBoolean(p.getProperty("friendsOnly", "false"));
            friendKeyCode = Integer.parseInt(p.getProperty("friendKey", Integer.toString(GLFW.GLFW_KEY_UNKNOWN)));
            FRIENDS.clear();
            String rawFriends = p.getProperty("friends", "");
            for (String s : rawFriends.split(",")) {
                String item = s.trim().toLowerCase(Locale.ROOT);
                if (!item.isEmpty()) FRIENDS.add(item);
            }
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
        p.setProperty("friendsOnly", Boolean.toString(friendsOnly));
        p.setProperty("friendKey", Integer.toString(friendKeyCode));
        p.setProperty("friends", String.join(",", FRIENDS));
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (OutputStream out = Files.newOutputStream(CONFIG_PATH)) {
                p.store(out, "Near HUD settings");
            }
        } catch (Exception ignored) {}
    }
}
